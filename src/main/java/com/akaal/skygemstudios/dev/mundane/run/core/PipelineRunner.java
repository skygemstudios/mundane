package com.akaal.skygemstudios.dev.mundane.run.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.yaml.YamlFiles;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.execution.PreparedStep;
import com.akaal.skygemstudios.dev.mundane.execution.StepPreparer;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineStep;
import com.akaal.skygemstudios.dev.mundane.run.RunService;
import com.akaal.skygemstudios.dev.mundane.run.dto.DeleteRunsResponse;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunDetail;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunEvent;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunEventType;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunQuery;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunStatus;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunStepDetail;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunSummary;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import com.akaal.skygemstudios.dev.mundane.template.core.DefaultTemplateService;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Executes pipelines step by step (each step is a Step Run of its template) and keeps the run history in
 * {@code {dataDir}/runs/{id}/run.json} + {@code steps/{index}.log}.
 */
@Slf4j
@Service
public class PipelineRunner implements RunService {

    private final DefaultTemplateService templates;
    private final StepPreparer preparer;
    private final EngineRegistry engines;
    private final YamlFiles files;
    private final Path root;
    private final Map<String, ActiveRun> active = new ConcurrentHashMap<>();

    public PipelineRunner(DefaultTemplateService templates, StepPreparer preparer, EngineRegistry engines, YamlFiles files,
                          MundaneProperties properties) {
        this.templates = templates;
        this.preparer = preparer;
        this.engines = engines;
        this.files = files;
        this.root = properties.runsDir();
    }

    /** The project a run belongs to. */
    public record ProjectRef(String id, String name) {
    }

    /** Starts a run in the background. Steps before {@code fromStep} are skipped (used by re-run). */
    public RunCreated start(PipelineDefinition pipeline, Map<String, Object> vars, int fromStep, String rerunOf, ProjectRef project) {
        ActiveRun run = new ActiveRun(pipeline, vars, fromStep, rerunOf, project);
        active.put(run.id, run);
        run.persist();
        Schedulers.boundedElastic().schedule(run::execute);
        return new RunCreated(run.id, pipeline.id(), pipeline.name(), RunStatus.RUNNING);
    }

    public boolean isRunning(String pipelineId) {
        return active.values().stream().anyMatch(r -> r.pipeline.id().equals(pipelineId) && r.status == RunStatus.RUNNING);
    }

    public Map<String, RunSummary> lastRunPerPipeline() {
        Map<String, RunSummary> last = new HashMap<>();
        for (RunSummary s : allSummaries()) {
            last.merge(s.pipelineId(), s, (a, b) -> a.startedAt().isAfter(b.startedAt()) ? a : b);
        }
        return last;
    }

    /** Key: {@code projectId + "/" + pipelineId}. */
    public Map<String, RunSummary> lastRunPerProjectPipeline() {
        Map<String, RunSummary> last = new HashMap<>();
        for (RunSummary s : allSummaries()) {
            if (s.projectId() != null) last.merge(s.projectId() + "/" + s.pipelineId(), s, (a, b) -> a.startedAt().isAfter(b.startedAt()) ? a : b);
        }
        return last;
    }

    public Map<String, RunSummary> lastRunPerProject() {
        Map<String, RunSummary> last = new HashMap<>();
        for (RunSummary s : allSummaries()) {
            if (s.projectId() != null) last.merge(s.projectId(), s, (a, b) -> a.startedAt().isAfter(b.startedAt()) ? a : b);
        }
        return last;
    }

    // ---------------------------------------------------------------- RunService

    @Override
    public Flux<RunSummary> listRuns(RunQuery query) {
        return blocking(() -> allSummaries().stream()
                .filter(s -> query.pipeline() == null || query.pipeline().equals(s.pipelineId()))
                .filter(s -> query.project() == null || query.project().equals(s.projectId()))
                .filter(s -> query.status() == null || query.status() == s.status())
                .sorted(Comparator.comparing(RunSummary::startedAt).reversed())
                .limit(query.limit() == null ? 100 : query.limit())
                .toList()).flatMapMany(Flux::fromIterable);
    }

    @Override
    public Mono<RunDetail> getRun(String runId) {
        return blocking(() -> detail(runId));
    }

    @Override
    public Flux<RunEvent> stream(String runId) {
        ActiveRun run = active.get(runId);
        if (run != null) return run.sink.asFlux();
        return getRun(runId).flatMapMany(d -> Flux.defer(() -> {
            List<RunEvent> events = new ArrayList<>();
            for (RunStepDetail step : d.steps()) {
                events.add(new RunEvent(RunEventType.STEP_STATUS, d.finishedAt(), step.index(), step.status(), null, null));
                readLog(runId, step.index()).lines()
                        .forEach(l -> events.add(new RunEvent(RunEventType.LOG, d.finishedAt(), step.index(), null, ExecutionContext.STDOUT, l)));
            }
            events.add(new RunEvent(RunEventType.RUN_STATUS, d.finishedAt(), null, d.status(), null, null));
            return Flux.fromIterable(events);
        }).subscribeOn(Schedulers.boundedElastic()));
    }

    @Override
    public Mono<String> stepLog(String runId, int stepIndex) {
        return blocking(() -> {
            RunDetail d = detail(runId);
            if (stepIndex >= d.steps().size()) throw new ResourceNotFoundException("Step", runId + "#" + stepIndex);
            return readLog(runId, stepIndex);
        });
    }

    @Override
    public Mono<Void> cancel(String runId) {
        return blocking(() -> {
            detail(runId);
            ActiveRun run = active.get(runId);
            if (run != null) run.cancel();
            return true;
        }).then();
    }

    @Override
    public Mono<RunCreated> rerun(String runId, Integer fromStep) {
        return blocking(() -> {
            RunDetail previous = detail(runId);
            if (previous.status() == RunStatus.RUNNING) throw new ResourceConflictException("Run " + runId + " is still running");
            PipelineDefinition snapshot = files.readYaml(dir(runId).resolve("pipeline.yaml"), PipelineDefinition.class)
                    .orElseThrow(() -> new ResourceNotFoundException("Pipeline snapshot of run", runId));
            PipelineDefinition pipeline = snapshot.id() == null ? snapshot.withId(previous.pipelineId()) : snapshot;
            int from = fromStep != null ? fromStep : previous.steps().stream()
                    .filter(s -> s.status() == RunStatus.FAILED || s.status() == RunStatus.CANCELLED || s.status() == RunStatus.SKIPPED)
                    .mapToInt(RunStepDetail::index).min().orElse(0);
            if (from >= pipeline.steps().size()) throw new ResourceConflictException("The pipeline has only " + pipeline.steps().size() + " steps");
            ProjectRef project = previous.projectId() == null ? null : new ProjectRef(previous.projectId(), previous.projectName());
            return start(pipeline, previous.variables(), from, runId, project);
        });
    }

    @Override
    public Mono<Void> deleteRun(String runId) {
        return blocking(() -> {
            RunDetail d = detail(runId);
            if (d.status() == RunStatus.RUNNING) throw new ResourceConflictException("Run " + runId + " is still running - cancel it first");
            active.remove(runId);
            YamlFiles.deleteRecursively(dir(runId));
            return true;
        }).then();
    }

    @Override
    public Mono<DeleteRunsResponse> deleteRuns(List<String> runIds) {
        return blocking(() -> {
            List<String> deleted = new ArrayList<>();
            List<DeleteRunsResponse.Skipped> skipped = new ArrayList<>();
            for (String id : new java.util.LinkedHashSet<>(runIds)) {
                Optional<RunDetail> run;
                try {
                    run = Optional.of(detail(id));
                } catch (ResourceNotFoundException e) {
                    run = Optional.empty();
                }
                if (run.isEmpty()) {
                    skipped.add(new DeleteRunsResponse.Skipped(id, "not found"));
                } else if (run.get().status() == RunStatus.RUNNING) {
                    skipped.add(new DeleteRunsResponse.Skipped(id, "still running"));
                } else {
                    active.remove(id);
                    YamlFiles.deleteRecursively(dir(id));
                    deleted.add(id);
                }
            }
            return new DeleteRunsResponse(deleted, skipped);
        });
    }

    // ---------------------------------------------------------------- storage

    private RunDetail detail(String runId) {
        ActiveRun run = active.get(runId);
        if (run != null) return run.detail();
        return files.readJson(dir(runId).resolve("run.json"), RunDetail.class).map(RunDetail::withPipelineIdFallback)
                .orElseThrow(() -> new ResourceNotFoundException("Run", runId));
    }

    private List<RunSummary> allSummaries() {
        Map<String, RunSummary> byId = new HashMap<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> dirs = Files.list(root)) {
                dirs.forEach(d -> files.readJson(d.resolve("run.json"), RunDetail.class).map(RunDetail::withPipelineIdFallback)
                        .ifPresent(r -> byId.put(r.id(), summary(r))));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        active.values().forEach(r -> byId.put(r.id, summary(r.detail())));
        return new ArrayList<>(byId.values());
    }

    private static RunSummary summary(RunDetail d) {
        String failed = d.steps().stream().filter(s -> s.status() == RunStatus.FAILED).map(RunStepDetail::name).findFirst().orElse(null);
        return new RunSummary(d.id(), d.pipelineId(), d.pipelineName(), d.status(), d.startedAt(), d.finishedAt(), d.durationMillis(), d.steps().size(), failed,
                d.projectId(), d.projectName());
    }

    private String readLog(String runId, int index) {
        return YamlFiles.read(dir(runId).resolve("steps").resolve(index + ".log")).orElse("");
    }

    private Path dir(String runId) {
        return root.resolve(runId);
    }

    private static <T> Mono<T> blocking(Callable<T> work) {
        return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());
    }

    // ---------------------------------------------------------------- one run

    private final class ActiveRun {
        private final String id = UUID.randomUUID().toString();
        private final PipelineDefinition pipeline;
        private final Map<String, Object> vars;
        private final int fromStep;
        private final String rerunOf;
        private final ProjectRef project;
        private final Sinks.Many<RunEvent> sink = Sinks.many().replay().all();
        private final Instant startedAt = Instant.now();
        private final RunStatus[] stepStatus;
        private final Integer[] exitCodes;
        private final Instant[] stepStarted;
        private final Instant[] stepFinished;
        private final String[] stepMessages;
        private final List<Runnable> cancelActions = new CopyOnWriteArrayList<>();
        private volatile RunStatus status = RunStatus.RUNNING;
        private volatile Instant finishedAt;
        private volatile String message;
        private volatile boolean cancelled;

        ActiveRun(PipelineDefinition pipeline, Map<String, Object> vars, int fromStep, String rerunOf, ProjectRef project) {
            this.project = project;
            this.pipeline = pipeline;
            this.vars = vars;
            this.fromStep = fromStep;
            this.rerunOf = rerunOf;
            int n = pipeline.steps().size();
            stepStatus = new RunStatus[n];
            exitCodes = new Integer[n];
            stepStarted = new Instant[n];
            stepFinished = new Instant[n];
            stepMessages = new String[n];
            java.util.Arrays.fill(stepStatus, RunStatus.PENDING);
            try {
                Files.createDirectories(dir(id).resolve("steps"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            files.writeYaml(dir(id).resolve("pipeline.yaml"), pipeline);
            emit(new RunEvent(RunEventType.RUN_STATUS, startedAt, null, RunStatus.RUNNING, null, null));
        }

        void execute() {
            boolean stop = false;
            int failures = 0;
            for (int i = 0; i < pipeline.steps().size(); i++) {
                PipelineStep step = pipeline.steps().get(i);
                if (i < fromStep) {
                    finishStep(i, RunStatus.SKIPPED, null, "Skipped - reused from run " + rerunOf);
                    continue;
                }
                if (stop || cancelled) {
                    finishStep(i, RunStatus.SKIPPED, null, cancelled ? "Skipped - run cancelled" : "Skipped - an earlier step failed");
                    continue;
                }
                RunStatus result = runStep(i, step);
                if (result == RunStatus.FAILED) {
                    if (step.continueOnError()) {
                        log(i, ExecutionContext.SYSTEM, "Step failed but continueOnError is set - continuing");
                    } else {
                        failures++;
                        stop = true;
                    }
                }
                if (result == RunStatus.CANCELLED) stop = true;
            }
            RunStatus finalStatus = cancelled ? RunStatus.CANCELLED : failures > 0 ? RunStatus.FAILED : RunStatus.SUCCEEDED;
            message = switch (finalStatus) {
                case SUCCEEDED -> "All steps succeeded";
                case CANCELLED -> "Cancelled by user";
                default -> "Step '" + java.util.stream.IntStream.range(0, stepStatus.length).filter(x -> stepStatus[x] == RunStatus.FAILED)
                        .mapToObj(x -> pipeline.steps().get(x).name()).findFirst().orElse("?") + "' failed";
            };
            finishedAt = Instant.now();
            status = finalStatus;
            persist();
            emit(new RunEvent(RunEventType.RUN_STATUS, finishedAt, null, finalStatus, null, null));
            sink.tryEmitComplete();
            Mono.delay(Duration.ofMinutes(10)).subscribe(t -> active.remove(id));
        }

        private RunStatus runStep(int index, PipelineStep step) {
            stepStarted[index] = Instant.now();
            setStepStatus(index, RunStatus.RUNNING);
            StepContext context = new StepContext(index);
            try {
                TemplateDefinition template = templates.resolve(step.template(), step.version());
                log(index, ExecutionContext.SYSTEM, "Step " + (index + 1) + "/" + pipeline.steps().size() + ": " + step.name()
                        + " (" + step.template() + "@" + step.version() + ", " + template.engine() + ")");
                PreparedStep prepared = preparer.prepare(template, step.inputs(), preparer.mergeVars(vars, step.vars()), step.timeoutSeconds());
                prepared.warnings().forEach(w -> log(index, ExecutionContext.SYSTEM, "warning: " + PreparedStep.describe(w)));
                if (prepared.hasErrors()) {
                    prepared.errors().forEach(e -> log(index, ExecutionContext.STDERR, "error: " + PreparedStep.describe(e)));
                    return finishStep(index, RunStatus.FAILED, null, "Pre-run checks failed: " + PreparedStep.describe(prepared.errors().getFirst()));
                }
                StepRunResult result = engines.get(prepared.step().engine()).execute(prepared.step(), context);
                return finishStep(index, map(result.status()), result.exitCode(), result.message());
            } catch (RuntimeException e) {
                log.error("Step {} of run {} crashed", index, id, e);
                log(index, ExecutionContext.STDERR, "error: " + e.getMessage());
                return finishStep(index, RunStatus.FAILED, null, e.getMessage());
            } finally {
                context.close();
            }
        }

        private RunStatus finishStep(int index, RunStatus s, Integer exitCode, String msg) {
            exitCodes[index] = exitCode;
            stepMessages[index] = msg;
            if (stepStarted[index] == null && s != RunStatus.SKIPPED) stepStarted[index] = Instant.now();
            stepFinished[index] = Instant.now();
            if (s != RunStatus.SKIPPED && msg != null) log(index, ExecutionContext.SYSTEM, s.name().toLowerCase() + ": " + msg);
            setStepStatus(index, s);
            return s;
        }

        private void setStepStatus(int index, RunStatus s) {
            stepStatus[index] = s;
            persist();
            emit(new RunEvent(RunEventType.STEP_STATUS, Instant.now(), index, s, null, null));
        }

        void cancel() {
            if (status != RunStatus.RUNNING || cancelled) return;
            cancelled = true;
            cancelActions.forEach(Runnable::run);
        }

        synchronized void log(int index, String stream, String line) {
            try (BufferedWriter w = Files.newBufferedWriter(dir(id).resolve("steps").resolve(index + ".log"), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                w.write(line);
                w.newLine();
            } catch (IOException ignored) {
                // keep streaming even when the log file cannot be written
            }
            emit(new RunEvent(RunEventType.LOG, Instant.now(), index, null, stream, line));
        }

        private synchronized void emit(RunEvent event) {
            sink.tryEmitNext(event);
        }

        synchronized void persist() {
            try {
                files.writeJson(dir(id).resolve("run.json"), detail());
            } catch (RuntimeException e) {
                log.warn("Could not store run {}", id, e);
            }
        }

        RunDetail detail() {
            List<RunStepDetail> steps = new ArrayList<>();
            for (int i = 0; i < pipeline.steps().size(); i++) {
                PipelineStep s = pipeline.steps().get(i);
                steps.add(new RunStepDetail(i, s.name(), s.template(), s.version(), stepStatus[i], exitCodes[i], stepStarted[i], stepFinished[i], stepMessages[i]));
            }
            Instant end = finishedAt != null ? finishedAt : Instant.now();
            return new RunDetail(id, pipeline.id(), pipeline.name(), status, vars, startedAt, finishedAt, Duration.between(startedAt, end).toMillis(),
                    steps, message, rerunOf, project == null ? null : project.id(), project == null ? null : project.name());
        }

        private RunStatus map(StepRunStatus s) {
            return switch (s) {
                case SUCCEEDED -> RunStatus.SUCCEEDED;
                case CANCELLED -> RunStatus.CANCELLED;
                case PENDING, RUNNING -> RunStatus.RUNNING;
                case FAILED, TIMED_OUT -> RunStatus.FAILED;
            };
        }

        /** Execution context of the step currently running. */
        private final class StepContext implements ExecutionContext, AutoCloseable {
            private final int index;
            private final List<Runnable> actions = new CopyOnWriteArrayList<>();
            private final Runnable cancelHook = () -> actions.forEach(Runnable::run);

            StepContext(int index) {
                this.index = index;
                cancelActions.add(cancelHook);
            }

            @Override
            public void log(String stream, String line) {
                ActiveRun.this.log(index, stream, line);
            }

            @Override
            public boolean isCancelled() {
                return cancelled;
            }

            @Override
            public void onCancel(Runnable action) {
                actions.add(action);
                if (cancelled) action.run();
            }

            @Override
            public void close() {
                cancelActions.remove(cancelHook);
            }
        }
    }

    Optional<ActiveRun> activeRun(String id) {
        return Optional.ofNullable(active.get(id));
    }
}
