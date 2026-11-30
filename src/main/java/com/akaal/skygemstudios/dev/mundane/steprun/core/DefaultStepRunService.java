package com.akaal.skygemstudios.dev.mundane.steprun.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException.FieldViolation;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.steprun.StepRunService;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StartStepRunRequest;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunCreated;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunDetail;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunEvent;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunEventType;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import com.akaal.skygemstudios.dev.mundane.template.core.DefaultTemplateService;
import com.akaal.skygemstudios.dev.mundane.execution.PreparedStep;
import com.akaal.skygemstudios.dev.mundane.execution.StepPreparer;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Executes single templates (Step Runs, the smallest unit of work).
 * Each run is stored under {@code {dataDir}/step-runs/{id}/} as {@code run.json} + {@code output.log};
 * live progress is published as server-sent events.
 */
@Slf4j
@Service
public class DefaultStepRunService implements StepRunService {

    private final DefaultTemplateService templates;
    private final StepPreparer preparer;
    private final EngineRegistry engines;
    private final Path root;
    private final JsonMapper json = JsonMapper.builder().disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
    private final Map<String, ActiveRun> active = new ConcurrentHashMap<>();

    public DefaultStepRunService(DefaultTemplateService templates, StepPreparer preparer,
                                 EngineRegistry engines, MundaneProperties properties) {
        this.templates = templates;
        this.preparer = preparer;
        this.engines = engines;
        this.root = properties.stepRunsDir();
    }

    @Override
    public Mono<StepRunCreated> start(StartStepRunRequest request) {
        return Mono.fromCallable(() -> {
            TemplateDefinition template = templates.resolve(request.templateName(), request.version());
            PreparedStep prepared = preparer.prepare(template, request.inputs(), request.vars(), null);
            if (prepared.hasErrors()) {
                throw new RequestValidationException(prepared.errors().stream()
                        .map(i -> new FieldViolation(i.field() + (i.line() != null ? " (line " + i.line() + ")" : ""), i.message(), null))
                        .toList());
            }
            RenderedStep step = prepared.step();
            List<ValidationIssue> problems = prepared.warnings();

            ActiveRun run = new ActiveRun(UUID.randomUUID().toString(), template, request.version(), step);
            active.put(run.id, run);
            run.persist();
            problems.forEach(w -> run.log(ExecutionContext.SYSTEM, "warning: " + w.message() + (w.line() != null ? " (line " + w.line() + ")" : "")));
            Schedulers.boundedElastic().schedule(run::execute);
            return new StepRunCreated(run.id, StepRunStatus.RUNNING);
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<StepRunDetail> get(String id) {
        return Mono.fromCallable(() -> {
            ActiveRun run = active.get(id);
            return run != null ? run.detail() : readDetail(id);
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<StepRunEvent> stream(String id) {
        ActiveRun run = active.get(id);
        if (run != null) {
            return run.sink.asFlux();
        }
        // finished in an earlier session: replay the stored log
        return get(id).flatMapMany(detail -> log(id).flatMapMany(text -> Flux.fromStream(text.lines())
                        .map(line -> new StepRunEvent(StepRunEventType.LOG, detail.finishedAt(), ExecutionContext.STDOUT, line, null)))
                .concatWithValues(new StepRunEvent(StepRunEventType.STATUS, detail.finishedAt(), null, null, detail.status())));
    }

    @Override
    public Mono<String> log(String id) {
        return Mono.fromCallable(() -> {
            Path file = dir(id).resolve("output.log");
            if (!Files.exists(file)) {
                readDetail(id); // 404 when the run does not exist
                return "";
            }
            return Files.readString(file);
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Void> cancel(String id) {
        return get(id).doOnNext(d -> {
            ActiveRun run = active.get(id);
            if (run != null) run.cancel();
        }).then();
    }

    private StepRunDetail readDetail(String id) {
        Path file = dir(id).resolve("run.json");
        if (!Files.exists(file)) throw new ResourceNotFoundException("Step run", id);
        try {
            return json.readValue(Files.readString(file), StepRunDetail.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path dir(String id) {
        return root.resolve(id);
    }

    // ------------------------------------------------------------------------

    private final class ActiveRun implements ExecutionContext {
        private final String id;
        private final TemplateDefinition template;
        private final String version;
        private final RenderedStep step;
        private final Sinks.Many<StepRunEvent> sink = Sinks.many().replay().all();
        private final List<Runnable> cancelActions = new CopyOnWriteArrayList<>();
        private final BufferedWriter logWriter;
        private final Instant startedAt = Instant.now();
        private volatile Instant finishedAt;
        private volatile StepRunStatus status = StepRunStatus.RUNNING;
        private volatile Integer exitCode;
        private volatile String message;
        private volatile boolean cancelled;

        ActiveRun(String id, TemplateDefinition template, String version, RenderedStep step) throws IOException {
            this.id = id;
            this.template = template;
            this.version = version;
            this.step = step;
            Files.createDirectories(dir(id));
            this.logWriter = Files.newBufferedWriter(dir(id).resolve("output.log"), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            sink.tryEmitNext(new StepRunEvent(StepRunEventType.STATUS, startedAt, null, null, status));
        }

        void execute() {
            StepRunResult result;
            try {
                result = engines.get(step.engine()).execute(step, this);
            } catch (RuntimeException e) {
                log.error("Step run {} crashed", id, e);
                log(SYSTEM, "Internal error: " + e.getMessage());
                result = StepRunResult.of(StepRunStatus.FAILED, null, e.getMessage());
            }
            finish(result);
        }

        private synchronized void finish(StepRunResult result) {
            status = result.status();
            exitCode = result.exitCode();
            message = result.message();
            finishedAt = Instant.now();
            try {
                logWriter.close();
            } catch (IOException ignored) {
                // log file is best effort
            }
            persist();
            sink.tryEmitNext(new StepRunEvent(StepRunEventType.STATUS, finishedAt, null, null, status));
            sink.tryEmitComplete();
            // keep it around briefly so late subscribers still get the live replay
            Mono.delay(Duration.ofMinutes(10)).subscribe(t -> active.remove(id));
        }

        void cancel() {
            if (status != StepRunStatus.RUNNING || cancelled) return;
            cancelled = true;
            log(SYSTEM, "Cancel requested");
            cancelActions.forEach(Runnable::run);
        }

        void persist() {
            try {
                Files.writeString(dir(id).resolve("run.json"), json.writeValueAsString(detail()));
            } catch (IOException e) {
                log.warn("Could not store step run {}", id, e);
            }
        }

        StepRunDetail detail() {
            Instant end = finishedAt != null ? finishedAt : Instant.now();
            return new StepRunDetail(id, template.name(), version, template.engine(), status, exitCode,
                    startedAt, finishedAt, Duration.between(startedAt, end).toMillis(), step.body(), message);
        }

        @Override
        public synchronized void log(String stream, String line) {
            try {
                if (finishedAt == null) {
                    logWriter.write(line);
                    logWriter.newLine();
                    logWriter.flush();
                }
            } catch (IOException ignored) {
                // keep streaming even if the log file cannot be written
            }
            sink.tryEmitNext(new StepRunEvent(StepRunEventType.LOG, Instant.now(), stream, line, null));
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void onCancel(Runnable action) {
            cancelActions.add(action);
            if (cancelled) action.run();
        }
    }
}
