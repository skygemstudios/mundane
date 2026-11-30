package com.akaal.skygemstudios.dev.mundane.project.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException.FieldViolation;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.validation.Slugs;
import com.akaal.skygemstudios.dev.mundane.detect.DetectionService;
import com.akaal.skygemstudios.dev.mundane.detect.dto.DetectedValue;
import com.akaal.skygemstudios.dev.mundane.pipeline.PipelineUsage;
import com.akaal.skygemstudios.dev.mundane.pipeline.core.DefaultPipelineService;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DryRunResponse;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.RequiredVariable;
import com.akaal.skygemstudios.dev.mundane.project.ProjectService;
import com.akaal.skygemstudios.dev.mundane.project.dto.CreateProjectRequest;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDefinition;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDetail;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectPipeline;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectVariable;
import com.akaal.skygemstudios.dev.mundane.project.dto.UpdateProjectRequest;
import com.akaal.skygemstudios.dev.mundane.run.core.PipelineRunner;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunSummary;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;

/**
 * Projects: one or more pipelines + the values of exactly the variables their templates use.
 * The variable set is always derived from the pipelines, so it follows them when steps change.
 */
@Service
public class DefaultProjectService implements ProjectService, PipelineUsage {

    private final ProjectRepository repository;
    private final DefaultPipelineService pipelines;
    private final PipelineRunner runner;
    private final DetectionService detection;

    public DefaultProjectService(ProjectRepository repository, DefaultPipelineService pipelines, PipelineRunner runner, DetectionService detection) {
        this.repository = repository;
        this.pipelines = pipelines;
        this.runner = runner;
        this.detection = detection;
    }

    @Override
    public Flux<ProjectDetail> listProjects() {
        return blocking(() -> {
            Runs runs = runs();
            return repository.all().stream().map(p -> detail(p, runs)).toList();
        }).flatMapMany(Flux::fromIterable);
    }

    @Override
    public Mono<ProjectDetail> getProject(String id) {
        return blocking(() -> detail(project(id), runs()));
    }

    @Override
    public Mono<ProjectDetail> createProject(CreateProjectRequest r) {
        return blocking(() -> {
            synchronized (repository) {
                String name = r.name().trim();
                requireFreeName(name, null);
                List<PipelineDefinition> chosen = pipelinesOf(r.pipelineIds());
                Instant now = Instant.now();
                ProjectDefinition p = ProjectDefinition.of(newId(name), name, blankToNull(r.description()), r.pipelineIds(),
                        keepRequired(chosen, r.variables()), now, now);
                repository.save(p);
                return detail(p, runs());
            }
        });
    }

    @Override
    public Mono<ProjectDetail> updateProject(String id, UpdateProjectRequest r) {
        return blocking(() -> {
            synchronized (repository) {
                ProjectDefinition existing = project(id);
                String name = r.name().trim();
                requireFreeName(name, id);
                List<PipelineDefinition> chosen = pipelinesOf(r.pipelineIds());
                ProjectDefinition p = ProjectDefinition.of(id, name, blankToNull(r.description()), r.pipelineIds(),
                        keepRequired(chosen, r.variables()), existing.createdAt(), Instant.now());
                repository.save(p);
                return detail(p, runs());
            }
        });
    }

    @Override
    public Mono<Void> deleteProject(String id) {
        return blocking(() -> {
            project(id);
            repository.delete(id);
            return true;
        }).then();
    }

    @Override
    public Mono<RunCreated> runProject(String id, String pipelineId) {
        return blocking(() -> {
            ProjectDefinition project = project(id);
            PipelineDefinition pipeline = chosenPipeline(project, pipelineId);
            if (pipeline.steps().isEmpty()) throw new ResourceConflictException("Pipeline '" + pipeline.name() + "' has no steps yet");
            Map<String, Object> vars = new LinkedHashMap<>();
            List<FieldViolation> missing = new ArrayList<>();
            for (RequiredVariable v : pipelines.requiredVariables(pipeline)) {
                String value = effectiveValue(project, v.name());
                if (value == null) missing.add(new FieldViolation("variables." + v.name(), "has no value", null));
                else vars.put(v.name(), value);
            }
            if (!missing.isEmpty()) throw new RequestValidationException(missing);
            return pipelines.startProjectRun(pipeline, vars, new PipelineRunner.ProjectRef(project.id(), project.name()));
        });
    }

    @Override
    public Mono<DryRunResponse> dryRunProject(String id, String pipelineId) {
        return blocking(() -> {
            ProjectDefinition project = project(id);
            PipelineDefinition pipeline = chosenPipeline(project, pipelineId);
            Map<String, Object> vars = new LinkedHashMap<>();
            for (RequiredVariable v : pipelines.requiredVariables(pipeline)) {
                String value = effectiveValue(project, v.name());
                if (value != null) vars.put(v.name(), value);
            }
            return pipelines.dryRun(pipeline, vars);
        });
    }

    /** The project's own value, else a value Mundane detects from the project's other values (e.g. javaVersion from pom.xml). */
    private String effectiveValue(ProjectDefinition project, String name) {
        String own = valueOf(project, name);
        if (own != null) return own;
        return detection.detect(name, project.variables() == null ? Map.of() : project.variables()).map(DetectedValue::value).orElse(null);
    }

    private static String valueOf(ProjectDefinition project, String name) {
        String value = project.variables() == null ? null : project.variables().get(name);
        return value == null || value.isBlank() ? null : value;
    }

    private PipelineDefinition chosenPipeline(ProjectDefinition project, String pipelineId) {
        List<String> ids = project.pipelines();
        String chosenId;
        if (pipelineId == null) {
            if (ids.size() != 1) throw new RequestValidationException("pipeline", "is required - the project has " + ids.size() + " pipelines");
            chosenId = ids.getFirst();
        } else if (!ids.contains(pipelineId)) {
            throw new RequestValidationException("pipeline", "'" + pipelineId + "' is not a pipeline of this project");
        } else {
            chosenId = pipelineId;
        }
        return pipelines.find(chosenId)
                .orElseThrow(() -> new ResourceConflictException("Pipeline '" + chosenId + "' no longer exists - remove it from the project"));
    }

    // ---------------------------------------------------------------- PipelineUsage

    @Override
    public List<String> usedBy(String pipelineId) {
        return repository.all().stream().filter(p -> p.pipelines().contains(pipelineId)).map(p -> "project '" + p.name() + "'").toList();
    }

    // ---------------------------------------------------------------- helpers

    private record Runs(Map<String, RunSummary> perProject, Map<String, RunSummary> perProjectPipeline) {
    }

    private Runs runs() {
        return new Runs(runner.lastRunPerProject(), runner.lastRunPerProjectPipeline());
    }

    private ProjectDetail detail(ProjectDefinition p, Runs runs) {
        Map<String, String> values = p.variables() == null ? Map.of() : p.variables();
        List<String> requiredNames = p.pipelines().stream().map(pipelines::find).flatMap(Optional::stream)
                .flatMap(pl -> pipelines.requiredVariables(pl).stream()).map(RequiredVariable::name).distinct().toList();
        Map<String, DetectedValue> detected = detection.detectAll(requiredNames, values);
        Map<String, Merged> merged = new LinkedHashMap<>();
        List<ProjectPipeline> pipelineViews = new ArrayList<>();
        for (String pipelineId : p.pipelines()) {
            Optional<PipelineDefinition> pipeline = pipelines.find(pipelineId);
            List<RequiredVariable> required = pipeline.map(pipelines::requiredVariables).orElse(List.of());
            List<String> missing = new ArrayList<>();
            for (RequiredVariable v : required) {
                Merged m = merged.computeIfAbsent(v.name(), k -> new Merged());
                if (m.description == null) m.description = v.description();
                if (m.defaultValue == null) m.defaultValue = v.defaultValue();
                if (m.defaultValue == null && detected.containsKey(v.name())) {
                    m.defaultValue = detected.get(v.name()).value();
                    m.detectedFrom = detected.get(v.name()).source();
                }
                v.usedBy().forEach(step -> m.usedBy.add(pipeline.get().name() + " › " + step));
                m.pipelineIds.add(pipelineId);
                String value = values.get(v.name());
                if ((value == null || value.isBlank()) && v.defaultValue() == null && !detected.containsKey(v.name())) missing.add(v.name());
            }
            RunSummary last = runs.perProjectPipeline().get(p.id() + "/" + pipelineId);
            boolean ready = pipeline.isPresent() && !pipeline.get().steps().isEmpty() && missing.isEmpty();
            pipelineViews.add(new ProjectPipeline(pipelineId, pipeline.map(PipelineDefinition::name).orElse(null),
                    pipeline.map(x -> x.steps().size()).orElse(0), missing, ready,
                    last == null ? null : last.status(), last == null ? null : last.startedAt(), last == null ? null : last.id()));
        }
        List<ProjectVariable> variables = merged.entrySet().stream().map(e -> {
            String value = values.get(e.getKey());
            Merged m = e.getValue();
            boolean missing = (value == null || value.isBlank()) && m.defaultValue == null;
            return new ProjectVariable(e.getKey(), value, m.defaultValue, m.description, List.copyOf(m.usedBy), List.copyOf(m.pipelineIds), m.detectedFrom, missing);
        }).toList();
        RunSummary last = runs.perProject().get(p.id());
        boolean ready = !pipelineViews.isEmpty() && pipelineViews.stream().allMatch(ProjectPipeline::ready);
        return new ProjectDetail(p.id(), p.name(), p.description(), pipelineViews, variables, ready,
                last == null ? null : last.status(), last == null ? null : last.startedAt(), last == null ? null : last.id(),
                p.createdAt(), p.updatedAt());
    }

    private static final class Merged {
        String description;
        String defaultValue;
        String detectedFrom;
        final Set<String> usedBy = new LinkedHashSet<>();
        final Set<String> pipelineIds = new LinkedHashSet<>();
    }

    /** Keeps only non-blank values of variables some pipeline actually uses. */
    private Map<String, String> keepRequired(List<PipelineDefinition> chosen, Map<String, String> values) {
        Map<String, String> kept = new LinkedHashMap<>();
        if (values == null) return kept;
        for (PipelineDefinition pipeline : chosen) {
            for (RequiredVariable v : pipelines.requiredVariables(pipeline)) {
                String value = values.get(v.name());
                if (value != null && !value.isBlank()) kept.put(v.name(), value.trim());
            }
        }
        return kept;
    }

    private List<PipelineDefinition> pipelinesOf(List<String> ids) {
        List<FieldViolation> problems = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<PipelineDefinition> found = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (!seen.add(id)) {
                problems.add(new FieldViolation("pipelineIds[" + i + "]", "is listed twice", id));
                continue;
            }
            Optional<PipelineDefinition> p = pipelines.find(id);
            if (p.isEmpty()) problems.add(new FieldViolation("pipelineIds[" + i + "]", "pipeline '" + id + "' does not exist", id));
            else found.add(p.get());
        }
        if (!problems.isEmpty()) throw new RequestValidationException(problems);
        return found;
    }

    private ProjectDefinition project(String id) {
        return repository.find(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
    }

    private void requireFreeName(String name, String exceptId) {
        if (repository.nameTaken(name, exceptId)) throw new ResourceConflictException("A project named '" + name + "' already exists");
    }

    private String newId(String name) {
        String base = Slugs.slugify(name, "project");
        String id = base;
        for (int i = 2; repository.exists(id); i++) id = base + "-" + i;
        return id;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static <T> Mono<T> blocking(Callable<T> work) {
        return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());
    }
}
