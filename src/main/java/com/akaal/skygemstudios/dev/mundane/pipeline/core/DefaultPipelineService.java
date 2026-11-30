package com.akaal.skygemstudios.dev.mundane.pipeline.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException.FieldViolation;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.common.validation.Slugs;
import com.akaal.skygemstudios.dev.mundane.engine.file.FileEngine;
import com.akaal.skygemstudios.dev.mundane.execution.PreparedStep;
import com.akaal.skygemstudios.dev.mundane.execution.StepPreparer;
import com.akaal.skygemstudios.dev.mundane.pipeline.PipelineService;
import com.akaal.skygemstudios.dev.mundane.pipeline.PipelineUsage;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.RequiredVariable;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.CreatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DryRunResponse;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DryRunStep;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DuplicatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineStep;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineSummary;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.StartPipelineRunRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.UpdatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.run.core.PipelineRunner;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunSummary;
import com.akaal.skygemstudios.dev.mundane.template.TemplateUsage;
import com.akaal.skygemstudios.dev.mundane.template.core.InputResolver;
import com.akaal.skygemstudios.dev.mundane.template.core.Placeholder;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRenderer;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRepository;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateValidator;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;

@Service
public class DefaultPipelineService implements PipelineService, TemplateUsage {

    private final PipelineRepository repository;
    private final TemplateRepository templates;
    private final TemplateRenderer renderer;
    private final InputResolver inputResolver;
    private final StepPreparer preparer;
    private final PipelineRunner runner;
    private final ObjectProvider<PipelineUsage> usages; // lazy: projects depend on pipelines

    public DefaultPipelineService(PipelineRepository repository, TemplateRepository templates, TemplateRenderer renderer,
                                  InputResolver inputResolver, StepPreparer preparer, PipelineRunner runner,
                                  ObjectProvider<PipelineUsage> usages) {
        this.repository = repository;
        this.templates = templates;
        this.renderer = renderer;
        this.inputResolver = inputResolver;
        this.preparer = preparer;
        this.runner = runner;
        this.usages = usages;
    }

    // ---------------------------------------------------------------- CRUD

    @Override
    public Flux<PipelineSummary> listPipelines() {
        return blockingMany(() -> {
            Map<String, RunSummary> lastRuns = runner.lastRunPerPipeline();
            return repository.all().stream().map(p -> {
                RunSummary last = lastRuns.get(p.id());
                return new PipelineSummary(p.id(), p.name(), p.description(), p.steps().stream().map(PipelineStep::template).toList(),
                        last == null ? null : last.status(), last == null ? null : last.startedAt(), last == null ? null : last.id(), p.updatedAt());
            }).toList();
        });
    }

    @Override
    public Mono<PipelineDefinition> getPipeline(String id) {
        return blocking(() -> pipeline(id));
    }

    @Override
    public Mono<PipelineDefinition> createPipeline(CreatePipelineRequest r) {
        return blocking(() -> {
            synchronized (repository) {
                String name = r.name().trim();
                requireFreeName(name, null);
                Instant now = Instant.now();
                PipelineDefinition p = new PipelineDefinition(newId(name), name, blankToNull(r.description()), List.of(), list(r.steps()), now, now);
                repository.save(p);
                return p;
            }
        });
    }

    @Override
    public Mono<PipelineDefinition> updatePipeline(String id, UpdatePipelineRequest r) {
        return blocking(() -> {
            synchronized (repository) {
                PipelineDefinition existing = pipeline(id);
                String name = r.name().trim();
                requireFreeName(name, id);
                PipelineDefinition p = new PipelineDefinition(id, name, blankToNull(r.description()), List.of(), list(r.steps()),
                        existing.createdAt(), Instant.now());
                repository.save(p);
                return p;
            }
        });
    }

    @Override
    public Mono<Void> deletePipeline(String id) {
        return blocking(() -> {
            PipelineDefinition p = pipeline(id);
            if (runner.isRunning(id)) throw new ResourceConflictException("Pipeline '" + p.name() + "' is running - cancel the run first");
            List<String> users = usages.orderedStream().flatMap(u -> u.usedBy(id).stream()).toList();
            if (!users.isEmpty()) throw new ResourceConflictException("Pipeline '" + p.name() + "' is used by " + String.join(", ", users));
            repository.delete(id);
            return true;
        }).then();
    }

    @Override
    public Mono<PipelineDefinition> duplicatePipeline(String id, DuplicatePipelineRequest r) {
        return blocking(() -> {
            synchronized (repository) {
                PipelineDefinition source = pipeline(id);
                String name = r.newName().trim();
                requireFreeName(name, null);
                Instant now = Instant.now();
                PipelineDefinition copy = new PipelineDefinition(newId(name), name, source.description(), List.of(), source.steps(), now, now);
                repository.save(copy);
                return copy;
            }
        });
    }

    // ---------------------------------------------------------------- required variables

    @Override
    public Flux<RequiredVariable> requiredVariables(String id) {
        return blockingMany(() -> requiredVariables(pipeline(id)));
    }

    /**
     * Variables referenced by the steps: template bodies (minus variables the step overrides itself),
     * step input values and step override values. Ordered by first use. Values come from projects only.
     */
    public List<RequiredVariable> requiredVariables(PipelineDefinition p) {
        Map<String, java.util.LinkedHashSet<String>> usedBy = new LinkedHashMap<>();
        for (PipelineStep step : p.steps()) {
            Set<String> refs = new java.util.LinkedHashSet<>();
            templateOf(step).ifPresent(t -> collectVars(t.body(), refs));
            refs.removeAll(step.vars().keySet());
            step.inputs().values().forEach(v -> collectVars(v, refs));
            step.vars().values().forEach(v -> collectVars(v, refs));
            refs.forEach(r -> usedBy.computeIfAbsent(r, k -> new java.util.LinkedHashSet<>()).add(step.name()));
        }
        return usedBy.entrySet().stream().map(e -> new RequiredVariable(e.getKey(), null, null, List.copyOf(e.getValue()))).toList();
    }

    /** Package-visible lookup for projects. */
    public Optional<PipelineDefinition> find(String id) {
        return repository.find(id);
    }

    /** Starts a run with already-resolved variables on behalf of a project. */
    public RunCreated startProjectRun(PipelineDefinition p, Map<String, Object> vars, PipelineRunner.ProjectRef project) {
        return runner.start(p, vars, 0, null, project);
    }

    // ---------------------------------------------------------------- validation / dry run

    @Override
    public Mono<ValidationReport> validatePipeline(String id) {
        return blocking(() -> validate(pipeline(id)));
    }

    ValidationReport validate(PipelineDefinition p) {
        List<ValidationIssue> issues = new ArrayList<>();
        if (p.steps().isEmpty()) issues.add(issue(Severity.WARNING, "steps", "The pipeline has no steps", "Add a template from the palette"));

        for (int i = 0; i < p.steps().size(); i++) {
            PipelineStep step = p.steps().get(i);
            String field = "steps[" + i + "]";
            Optional<TemplateDefinition> template = templateOf(step);
            if (!templates.exists(step.template())) {
                issues.add(issue(Severity.ERROR, field + ".template", "Step '" + step.name() + "': template '" + step.template() + "' does not exist", null));
                continue;
            }
            if (template.isEmpty()) {
                issues.add(issue(Severity.ERROR, field + ".version", "Step '" + step.name() + "': " + step.template() + "@" + step.version() + " does not exist", null));
                continue;
            }
            TemplateDefinition t = template.get();
            if ("draft".equals(step.version())) {
                issues.add(issue(Severity.WARNING, field + ".version", "Step '" + step.name() + "' uses the draft of " + step.template(),
                        "Publish the template and pin the version so the pipeline does not change unexpectedly"));
            } else if (t.status() == TemplateStatus.DEPRECATED) {
                issues.add(issue(Severity.WARNING, field + ".version", "Step '" + step.name() + "' uses deprecated " + step.template() + "@" + step.version(), null));
            }
            Map<String, InputDefinition> declared = new LinkedHashMap<>();
            t.inputs().forEach(in -> declared.put(in.name(), in));
            step.inputs().forEach((key, value) -> {
                InputDefinition def = declared.get(key);
                if (def == null) {
                    issues.add(issue(Severity.WARNING, field + ".inputs." + key, "Step '" + step.name() + "': " + step.template() + " has no input '" + key + "'", null));
                } else if (!(value instanceof String s && s.contains("{{")) && value != null && !(value instanceof String s2 && s2.isBlank())) {
                    try {
                        inputResolver.coerce(def, value);
                    } catch (IllegalArgumentException e) {
                        issues.add(issue(Severity.ERROR, field + ".inputs." + key, "Step '" + step.name() + "': input '" + key + "' " + e.getMessage(), null));
                    }
                }
            });
            for (InputDefinition in : t.inputs()) {
                boolean provided = step.inputs().get(in.name()) != null && !String.valueOf(step.inputs().get(in.name())).isBlank();
                boolean hasDefault = in.defaultValue() != null && !String.valueOf(in.defaultValue()).isBlank();
                if (in.required() && !provided && !hasDefault) {
                    issues.add(issue(Severity.ERROR, field + ".inputs." + in.name(), "Step '" + step.name() + "': required input '" + in.name() + "' has no value", null));
                }
            }
        }
        List<String> needed = requiredVariables(p).stream().map(RequiredVariable::name).toList();
        if (!needed.isEmpty()) {
            issues.add(issue(Severity.INFO, "variables", "Projects using this pipeline provide: " + String.join(", ", needed), null));
        }
        return TemplateValidator.report(issues);
    }

    @Override
    public Mono<DryRunResponse> dryRun(String id, StartPipelineRunRequest request) {
        return blocking(() -> dryRun(pipeline(id), request.variables()));
    }

    /** Renders every step with the given variable values and runs all pre-run checks - executes nothing. */
    public DryRunResponse dryRun(PipelineDefinition p, Map<String, Object> provided) {
        {
            List<ValidationIssue> pipelineIssues = new ArrayList<>(validate(p).issues());
            Map<String, Object> vars = resolveVariables(p, provided, pipelineIssues);
            List<DryRunStep> steps = new ArrayList<>();
            Map<String, String> plannedFiles = new LinkedHashMap<>(); // path -> step that writes it
            for (int i = 0; i < p.steps().size(); i++) {
                PipelineStep step = p.steps().get(i);
                Optional<TemplateDefinition> template = templateOf(step);
                if (template.isEmpty()) {
                    steps.add(new DryRunStep(i, step.name(), step.template(), step.version(), null, Map.of(),
                            TemplateValidator.report(List.of(issue(Severity.ERROR, "template", "Template version not found", null)))));
                    continue;
                }
                PreparedStep prepared = preparer.prepare(template.get(), step.inputs(), preparer.mergeVars(vars, step.vars()), step.timeoutSeconds());
                List<ValidationIssue> stepIssues = prepared.issues().stream().map(issue -> plannedFiles.entrySet().stream()
                        .filter(f -> issue.severity() == Severity.ERROR && issue.message().contains(f.getKey()))
                        .findFirst()
                        .map(f -> new ValidationIssue(Severity.INFO, issue.field(), issue.line(),
                                issue.message() + " yet - it is written by step '" + f.getValue() + "'", null))
                        .orElse(issue)).toList();
                if (prepared.step() != null && FileEngine.ID.equals(prepared.step().engine())) {
                    plannedFiles.put(String.valueOf(prepared.step().body().get("path")).trim(), step.name());
                }
                steps.add(new DryRunStep(i, step.name(), step.template(), step.version(), template.get().engine(),
                        prepared.step() == null ? Map.of() : prepared.step().body(), TemplateValidator.report(stepIssues)));
            }
            ValidationReport pipelineReport = TemplateValidator.report(pipelineIssues);
            boolean valid = pipelineReport.valid() && steps.stream().allMatch(s -> s.validation().valid());
            return new DryRunResponse(valid, vars, pipelineReport, steps);
        }
    }

    @Override
    public Mono<RunCreated> startRun(String id, StartPipelineRunRequest request) {
        return blocking(() -> {
            PipelineDefinition p = pipeline(id);
            List<ValidationIssue> issues = new ArrayList<>();
            Map<String, Object> vars = resolveVariables(p, request.variables(), issues);
            if (!issues.isEmpty()) {
                throw new RequestValidationException(issues.stream().map(i -> new FieldViolation(i.field(), i.message(), null)).toList());
            }
            return runner.start(p, vars, 0, null, null);
        });
    }

    // ---------------------------------------------------------------- TemplateUsage

    @Override
    public boolean isTemplateUsed(String templateName) {
        return repository.all().stream().anyMatch(p -> p.steps().stream().anyMatch(s -> s.template().equals(templateName)));
    }

    // ---------------------------------------------------------------- helpers

    /** Values for exactly the variables the steps use; missing ones are reported as issues. */
    Map<String, Object> resolveVariables(PipelineDefinition p, Map<String, Object> provided, List<ValidationIssue> issues) {
        Map<String, Object> vars = new LinkedHashMap<>();
        for (RequiredVariable v : requiredVariables(p)) {
            Object value = provided == null ? null : provided.get(v.name());
            if (value == null || String.valueOf(value).isBlank()) {
                issues.add(new ValidationIssue(Severity.ERROR, "variables." + v.name(), null, "has no value", null));
            } else {
                vars.put(v.name(), value);
            }
        }
        return vars;
    }

    private void collectVars(Object value, Set<String> used) {
        switch (value) {
            case String s -> renderer.placeholders(s).stream().filter(Placeholder::isVariable)
                    .map(ph -> ph.name().substring(Placeholder.VARS_PREFIX.length()).split("\\.")[0]).forEach(used::add);
            case Map<?, ?> m -> m.values().forEach(v -> collectVars(v, used));
            case List<?> l -> l.forEach(v -> collectVars(v, used));
            case null, default -> {
            }
        }
    }

    private Optional<TemplateDefinition> templateOf(PipelineStep step) {
        if (!templates.exists(step.template())) return Optional.empty();
        return "draft".equals(step.version()) ? templates.draft(step.template()) : templates.version(step.template(), Integer.parseInt(step.version()));
    }

    private PipelineDefinition pipeline(String id) {
        return repository.find(id).orElseThrow(() -> new ResourceNotFoundException("Pipeline", id));
    }

    private void requireFreeName(String name, String exceptId) {
        if (repository.nameTaken(name, exceptId)) {
            throw new ResourceConflictException("A pipeline named '" + name + "' already exists");
        }
    }

    /** URL-safe id from the name; a numeric suffix keeps it unique. */
    private String newId(String name) {
        String base = Slugs.slugify(name, "pipeline");
        String id = base;
        for (int i = 2; repository.exists(id); i++) id = base + "-" + i;
        return id;
    }

    private static ValidationIssue issue(Severity severity, String field, String message, String hint) {
        return new ValidationIssue(severity, field, null, message, hint);
    }

    private static <T> List<T> list(List<T> list) {
        return list == null ? List.of() : List.copyOf(list);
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
