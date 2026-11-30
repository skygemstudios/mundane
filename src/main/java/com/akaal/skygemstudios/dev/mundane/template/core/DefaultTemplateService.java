package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.template.TemplateService;
import com.akaal.skygemstudios.dev.mundane.template.TemplateUsage;
import com.akaal.skygemstudios.dev.mundane.template.dto.CreateTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.ImportTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewResponse;
import com.akaal.skygemstudios.dev.mundane.template.dto.SaveDraftRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDetail;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDiff;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateQuery;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateStatus;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateSummary;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateVersionInfo;
import com.github.difflib.DiffUtils;
import com.github.difflib.UnifiedDiffUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.core.JacksonException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

@Service
public class DefaultTemplateService implements TemplateService {

    private final TemplateRepository repository;
    private final TemplateValidator validator;
    private final TemplateRenderer renderer;
    private final InputResolver inputResolver;
    private final EngineRegistry engines;
    private final RequestValidator requestValidator;
    private final ObjectProvider<TemplateUsage> usages; // lazy: pipelines depend on templates

    public DefaultTemplateService(TemplateRepository repository, TemplateValidator validator, TemplateRenderer renderer,
                                  InputResolver inputResolver, EngineRegistry engines, RequestValidator requestValidator,
                                  ObjectProvider<TemplateUsage> usages) {
        this.repository = repository;
        this.validator = validator;
        this.renderer = renderer;
        this.inputResolver = inputResolver;
        this.engines = engines;
        this.requestValidator = requestValidator;
        this.usages = usages;
    }

    // ---------------------------------------------------------------- templates

    @Override
    public Flux<TemplateSummary> listTemplates(TemplateQuery query) {
        return blockingMany(() -> repository.names().stream()
                .map(this::summary).flatMap(Optional::stream)
                .filter(s -> query.engine() == null || query.engine().equals(s.engine()))
                .filter(s -> query.category() == null || query.category().equalsIgnoreCase(s.category()))
                .filter(s -> matches(s, query.q()))
                .toList());
    }

    @Override
    public Mono<TemplateDefinition> createTemplate(CreateTemplateRequest r) {
        return blocking(() -> {
            engines.get(r.engine());
            synchronized (repository) {
                if (repository.exists(r.name())) {
                    throw new ResourceConflictException("Template '" + r.name() + "' already exists");
                }
                Instant now = Instant.now();
                TemplateDefinition draft = new TemplateDefinition(r.name(), 1, r.engine(), blankToNull(r.description()),
                        blankToNull(r.category()), TemplateStatus.DRAFT, inputs(r.inputs()), body(r.body()), now, now);
                repository.saveDraft(draft);
                return draft;
            }
        });
    }

    @Override
    public Mono<TemplateDetail> getTemplate(String name) {
        return blocking(() -> {
            TemplateSummary summary = summary(name).orElseThrow(() -> notFound(name));
            return new TemplateDetail(summary, repository.versions(name).stream().map(this::info).toList());
        });
    }

    @Override
    public Mono<Void> deleteTemplate(String name) {
        return blocking(() -> {
            requireExists(name);
            if (usages.orderedStream().anyMatch(u -> u.isTemplateUsed(name))) {
                throw new ResourceConflictException("Template '" + name + "' is used by a pipeline");
            }
            repository.deleteTemplate(name);
            return true;
        }).then();
    }

    // ---------------------------------------------------------------- draft

    @Override
    public Mono<TemplateDefinition> getDraft(String name) {
        return blocking(() -> draftOf(name));
    }

    @Override
    public Mono<TemplateDefinition> saveDraft(String name, SaveDraftRequest r) {
        return blocking(() -> {
            engines.get(r.engine());
            synchronized (repository) {
                requireExists(name);
                Instant now = Instant.now();
                Optional<TemplateDefinition> existing = repository.draft(name);
                int version = existing.map(TemplateDefinition::version).orElse(repository.latestVersion(name) + 1);
                TemplateDefinition draft = new TemplateDefinition(name, version, r.engine(), blankToNull(r.description()),
                        blankToNull(r.category()), TemplateStatus.DRAFT, inputs(r.inputs()), body(r.body()),
                        existing.map(TemplateDefinition::createdAt).orElse(now), now);
                repository.saveDraft(draft);
                return draft;
            }
        });
    }

    @Override
    public Mono<Void> discardDraft(String name) {
        return blocking(() -> {
            synchronized (repository) {
                draftOf(name);
                repository.deleteDraft(name);
                if (repository.versions(name).isEmpty()) {
                    repository.deleteTemplate(name); // a never-published template has nothing left
                }
                return true;
            }
        }).then();
    }

    @Override
    public Mono<ValidationReport> validateDraft(String name) {
        return blocking(() -> validator.validate(content(draftOf(name))));
    }

    @Override
    public Mono<PreviewResponse> previewDraft(String name, PreviewRequest request) {
        return blocking(() -> {
            TemplateDefinition draft = draftOf(name);
            ValidationReport definition = validator.validate(content(draft));
            if (!definition.valid()) {
                return new PreviewResponse(Map.of(), definition);
            }
            InputResolver.Resolution inputs = inputResolver.resolve(draft.inputs(), request.inputs());
            RenderedStep step = render(draft, inputs.values(), request.vars());
            List<ValidationIssue> issues = new ArrayList<>(inputs.issues());
            issues.addAll(validator.validateRendered(step).issues());
            return new PreviewResponse(step.body(), TemplateValidator.report(issues));
        });
    }

    @Override
    public Mono<TemplateDefinition> publishDraft(String name) {
        return blocking(() -> {
            synchronized (repository) {
                TemplateDefinition draft = draftOf(name);
                ValidationReport report = validator.validate(content(draft));
                if (!report.valid()) {
                    long errors = report.issues().stream().filter(i -> i.severity() == Severity.ERROR).count();
                    throw new ResourceConflictException("Draft has " + errors + " validation error(s) and cannot be published");
                }
                int version = Math.max(draft.version(), repository.latestVersion(name) + 1);
                TemplateDefinition published = new TemplateDefinition(name, version, draft.engine(), draft.description(),
                        draft.category(), TemplateStatus.PUBLISHED, draft.inputs(), draft.body(), draft.createdAt(), Instant.now());
                repository.saveVersion(published);
                repository.deleteDraft(name);
                return published;
            }
        });
    }

    // ---------------------------------------------------------------- versions

    @Override
    public Flux<TemplateVersionInfo> listVersions(String name) {
        return blockingMany(() -> {
            requireExists(name);
            return repository.versions(name).stream().map(this::info).toList();
        });
    }

    @Override
    public Mono<TemplateDefinition> getVersion(String name, int version) {
        return blocking(() -> versionOf(name, version));
    }

    @Override
    public Mono<TemplateVersionInfo> deprecateVersion(String name, int version) {
        return blocking(() -> {
            synchronized (repository) {
                TemplateDefinition v = versionOf(name, version);
                if (v.status() != TemplateStatus.DEPRECATED) {
                    v = new TemplateDefinition(v.name(), v.version(), v.engine(), v.description(), v.category(),
                            TemplateStatus.DEPRECATED, v.inputs(), v.body(), v.createdAt(), Instant.now());
                    repository.saveVersion(v);
                }
                return info(v);
            }
        });
    }

    @Override
    public Mono<TemplateDefinition> createDraftFromVersion(String name, int version) {
        return blocking(() -> {
            synchronized (repository) {
                TemplateDefinition v = versionOf(name, version);
                if (repository.draft(name).isPresent()) {
                    throw new ResourceConflictException("Template '" + name + "' already has a draft - save, publish or discard it first");
                }
                Instant now = Instant.now();
                TemplateDefinition draft = new TemplateDefinition(name, repository.latestVersion(name) + 1, v.engine(),
                        v.description(), v.category(), TemplateStatus.DRAFT, v.inputs(), v.body(), now, now);
                repository.saveDraft(draft);
                return draft;
            }
        });
    }

    @Override
    public Mono<TemplateDiff> diff(String name, int fromVersion, int toVersion) {
        return blocking(() -> {
            List<String> from = lines(versionOf(name, fromVersion));
            List<String> to = lines(versionOf(name, toVersion));
            List<String> unified = UnifiedDiffUtils.generateUnifiedDiff(
                    name + " v" + fromVersion, name + " v" + toVersion, from, DiffUtils.diff(from, to), 3);
            return new TemplateDiff(name, fromVersion, toVersion, String.join("\n", unified));
        });
    }

    // ---------------------------------------------------------------- import / export

    @Override
    public Mono<TemplateDefinition> importTemplate(ImportTemplateRequest request) {
        return blocking(() -> {
            TemplateDocument imported;
            try {
                imported = repository.fromYaml(request.yaml(), TemplateDocument.class);
            } catch (JacksonException e) {
                throw new RequestValidationException("yaml", "is not a valid template: " + e.getOriginalMessage());
            }
            if (imported == null) {
                throw new RequestValidationException("yaml", "is empty");
            }
            CreateTemplateRequest asRequest = new CreateTemplateRequest(imported.name(), imported.engine(),
                    imported.description(), imported.category(), imported.inputs(), imported.body());
            requestValidator.validateNow(asRequest);
            engines.get(imported.engine());
            synchronized (repository) {
                if (repository.draft(imported.name()).isPresent()) {
                    throw new ResourceConflictException("Template '" + imported.name() + "' already has a draft - publish or discard it first");
                }
                Instant now = Instant.now();
                TemplateDefinition draft = new TemplateDefinition(imported.name(), repository.latestVersion(imported.name()) + 1,
                        imported.engine(), blankToNull(imported.description()), blankToNull(imported.category()),
                        TemplateStatus.DRAFT, inputs(imported.inputs()), body(imported.body()), now, now);
                repository.saveDraft(draft);
                return draft;
            }
        });
    }

    @Override
    public Mono<String> exportVersion(String name, int version) {
        return blocking(() -> repository.toYaml(versionOf(name, version)));
    }

    // ---------------------------------------------------------------- shared with step runs

    /** Applies the engine's schema defaults to the body, then renders every placeholder. */
    public RenderedStep render(TemplateDefinition template, Map<String, Object> inputs, Map<String, Object> vars) {
        Map<String, Object> body = new LinkedHashMap<>();
        Object properties = engines.get(template.engine()).describe().bodySchema().get("properties");
        if (properties instanceof Map<?, ?> props) {
            props.forEach((key, schema) -> {
                if (schema instanceof Map<?, ?> s && s.containsKey("default")) body.put(String.valueOf(key), s.get("default"));
            });
        }
        body.putAll(template.body());
        return new RenderedStep(template.engine(), renderer.render(body, inputs, vars == null ? Map.of() : vars));
    }

    public TemplateDefinition resolve(String name, String version) {
        return "draft".equals(version) ? draftOf(name) : versionOf(name, Integer.parseInt(version));
    }

    // ---------------------------------------------------------------- helpers

    private Optional<TemplateSummary> summary(String name) {
        Optional<TemplateDefinition> draft = repository.draft(name);
        List<TemplateDefinition> versions = repository.versions(name);
        Optional<TemplateDefinition> latest = versions.stream().findFirst();
        return draft.or(() -> latest).map(ref -> new TemplateSummary(name, ref.engine(), ref.description(), ref.category(),
                latest.map(TemplateDefinition::version).orElse(null), draft.isPresent()));
    }

    private TemplateDefinition draftOf(String name) {
        requireExists(name);
        return repository.draft(name).orElseThrow(() -> new ResourceNotFoundException("Draft of template", name));
    }

    private TemplateDefinition versionOf(String name, int version) {
        requireExists(name);
        return repository.version(name, version).orElseThrow(() -> new ResourceNotFoundException("Template version", name + "@" + version));
    }

    private void requireExists(String name) {
        if (!repository.exists(name)) throw notFound(name);
    }

    private static ResourceNotFoundException notFound(String name) {
        return new ResourceNotFoundException("Template", name);
    }

    /** Content only - version, status and timestamps would make every diff noisy. */
    private List<String> lines(TemplateDefinition d) {
        return repository.toYaml(new TemplateDocument(d.name(), d.engine(), d.description(), d.category(), d.inputs(), d.body()))
                .lines().toList();
    }

    private static TemplateContent content(TemplateDefinition d) {
        return new TemplateContent(d.engine(), d.inputs(), d.body());
    }

    private TemplateVersionInfo info(TemplateDefinition d) {
        return new TemplateVersionInfo(d.version(), d.status(), d.updatedAt(), repository.isVerified(d.name(), d.version()));
    }

    private static boolean matches(TemplateSummary s, String q) {
        if (q == null) return true;
        String needle = q.toLowerCase();
        return s.name().contains(needle) || (s.description() != null && s.description().toLowerCase().contains(needle));
    }

    private static List<InputDefinition> inputs(List<InputDefinition> inputs) {
        return inputs == null ? List.of() : List.copyOf(inputs);
    }

    private static Map<String, Object> body(Map<String, Object> body) {
        return body == null ? Map.of() : new LinkedHashMap<>(body);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static <T> Mono<T> blocking(Callable<T> work) {
        return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());
    }

    private static <T> Flux<T> blockingMany(Callable<List<T>> work) {
        return blocking(work).flatMapMany(Flux::fromIterable);
    }
}
