package com.akaal.skygemstudios.dev.mundane.templatetest.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.yaml.YamlFiles;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.file.FileEngine;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.execution.PreparedStep;
import com.akaal.skygemstudios.dev.mundane.execution.StepPreparer;
import com.akaal.skygemstudios.dev.mundane.format.FileFormat;
import com.akaal.skygemstudios.dev.mundane.format.FormatValidators;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import com.akaal.skygemstudios.dev.mundane.template.core.DefaultTemplateService;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRepository;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.templatetest.TemplateTestService;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.SaveTestsRequest;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TemplateTestCase;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestCaseResult;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestExpectations;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunCreated;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunDetail;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunEvent;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class DefaultTemplateTestService implements TemplateTestService {

    private static final Set<String> SKIP_COPY = Set.of("node_modules", ".git", ".idea", ".gradle");

    private final TemplateRepository repository;
    private final DefaultTemplateService templates;
    private final StepPreparer preparer;
    private final EngineRegistry engines;
    private final FormatValidators formats;
    private final DockerCli docker;
    private final YamlFiles files;
    private final Path root;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<String, ActiveTestRun> active = new ConcurrentHashMap<>();

    public DefaultTemplateTestService(TemplateRepository repository, DefaultTemplateService templates, StepPreparer preparer,
                                      EngineRegistry engines, FormatValidators formats, DockerCli docker, YamlFiles files,
                                      MundaneProperties properties) {
        this.repository = repository;
        this.templates = templates;
        this.preparer = preparer;
        this.engines = engines;
        this.formats = formats;
        this.docker = docker;
        this.files = files;
        this.root = properties.testRunsDir();
    }

    /** File shape of {@code templates/{name}/tests.yaml}. */
    public record TestSuite(List<TemplateTestCase> tests) {
    }

    @Override
    public Flux<TemplateTestCase> getTests(String templateName) {
        return blocking(() -> tests(templateName)).flatMapMany(Flux::fromIterable);
    }

    @Override
    public Flux<TemplateTestCase> saveTests(String templateName, SaveTestsRequest request) {
        return blocking(() -> {
            requireTemplate(templateName);
            files.writeYaml(repository.testsFile(templateName), new TestSuite(request.tests()));
            return request.tests();
        }).flatMapMany(Flux::fromIterable);
    }

    @Override
    public Mono<TestRunCreated> runTests(String templateName, String version) {
        return blocking(() -> {
            TemplateDefinition template = templates.resolve(templateName, version);
            List<TemplateTestCase> cases = tests(templateName);
            if (cases.isEmpty()) throw new ResourceConflictException("Template '" + templateName + "' has no test cases");
            ActiveTestRun run = new ActiveTestRun(template, version, cases);
            active.put(run.id, run);
            Schedulers.boundedElastic().schedule(run::execute);
            return new TestRunCreated(run.id, TestRunStatus.RUNNING, cases.size());
        });
    }

    @Override
    public Mono<TestRunDetail> getTestRun(String id) {
        return blocking(() -> {
            ActiveTestRun run = active.get(id);
            if (run != null) return run.detail();
            return files.readJson(root.resolve(id + ".json"), TestRunDetail.class).orElseThrow(() -> new ResourceNotFoundException("Test run", id));
        });
    }

    @Override
    public Flux<TestRunEvent> stream(String id) {
        ActiveTestRun run = active.get(id);
        if (run != null) return run.sink.asFlux();
        return getTestRun(id).flatMapMany(d -> {
            List<TestRunEvent> events = new ArrayList<>();
            d.results().forEach(r -> events.add(new TestRunEvent("CASE_STATUS", d.finishedAt(), r.index(), r.status(), null)));
            events.add(new TestRunEvent("RUN_STATUS", d.finishedAt(), null, d.status(), null));
            return Flux.fromIterable(events);
        });
    }

    private List<TemplateTestCase> tests(String templateName) {
        requireTemplate(templateName);
        return files.readYaml(repository.testsFile(templateName), TestSuite.class)
                .map(TestSuite::tests).map(t -> t == null ? List.<TemplateTestCase>of() : t).orElse(List.of());
    }

    private void requireTemplate(String name) {
        if (!repository.exists(name)) throw new ResourceNotFoundException("Template", name);
    }

    private static <T> Mono<T> blocking(Callable<T> work) {
        return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());
    }

    // ---------------------------------------------------------------- one test run

    private final class ActiveTestRun {
        private final String id = UUID.randomUUID().toString();
        private final TemplateDefinition template;
        private final String version;
        private final List<TemplateTestCase> cases;
        private final TestCaseResult[] results;
        private final Sinks.Many<TestRunEvent> sink = Sinks.many().replay().all();
        private final Instant startedAt = Instant.now();
        private volatile Instant finishedAt;
        private volatile TestRunStatus status = TestRunStatus.RUNNING;

        ActiveTestRun(TemplateDefinition template, String version, List<TemplateTestCase> cases) {
            this.template = template;
            this.version = version;
            this.cases = cases;
            this.results = new TestCaseResult[cases.size()];
            for (int i = 0; i < cases.size(); i++) {
                results[i] = new TestCaseResult(i, cases.get(i).name(), TestRunStatus.PENDING, null, List.of());
            }
        }

        void execute() {
            for (int i = 0; i < cases.size(); i++) {
                results[i] = new TestCaseResult(i, cases.get(i).name(), TestRunStatus.RUNNING, null, List.of());
                sink.tryEmitNext(new TestRunEvent("CASE_STATUS", Instant.now(), i, TestRunStatus.RUNNING, null));
                long start = System.nanoTime();
                List<String> failures;
                try {
                    failures = runCase(i, cases.get(i));
                } catch (RuntimeException e) {
                    log.warn("Test case {} of {} crashed", i, template.name(), e);
                    failures = List.of("Error: " + e.getMessage());
                }
                TestRunStatus caseStatus = failures.isEmpty() ? TestRunStatus.PASSED : TestRunStatus.FAILED;
                results[i] = new TestCaseResult(i, cases.get(i).name(), caseStatus, Duration.ofNanos(System.nanoTime() - start).toMillis(), failures);
                for (String failure : failures) log(i, "✗ " + failure);
                sink.tryEmitNext(new TestRunEvent("CASE_STATUS", Instant.now(), i, caseStatus, null));
            }
            status = java.util.Arrays.stream(results).allMatch(r -> r.status() == TestRunStatus.PASSED) ? TestRunStatus.PASSED : TestRunStatus.FAILED;
            finishedAt = Instant.now();
            TestRunDetail detail = detail();
            files.writeJson(root.resolve(id + ".json"), detail);
            if (status == TestRunStatus.PASSED && !"draft".equals(version)) {
                repository.markVerified(template.name(), template.version(), json.writeValueAsString(detail));
            }
            sink.tryEmitNext(new TestRunEvent("RUN_STATUS", finishedAt, null, status, null));
            sink.tryEmitComplete();
            reactor.core.publisher.Mono.delay(Duration.ofMinutes(10)).subscribe(t -> active.remove(id));
        }

        private List<String> runCase(int index, TemplateTestCase testCase) {
            Path sandbox = null;
            List<String> logs = new ArrayList<>();
            try {
                sandbox = Files.createTempDirectory("mundane-test-");
                if (testCase.projectDir() != null && !testCase.projectDir().isBlank()) {
                    Path source = Path.of(testCase.projectDir());
                    if (!Files.isDirectory(source)) return List.of("Sample project does not exist: " + source);
                    copy(source, sandbox);
                }
                Map<String, Object> vars = new LinkedHashMap<>();
                vars.put("projectDir", sandbox.toString());
                vars.put("appName", "mundane-test");
                vars.put("port", "18080");
                if (testCase.vars() != null) vars.putAll(testCase.vars());
                log(index, "Sandbox: " + sandbox);

                PreparedStep prepared = preparer.prepare(template, testCase.inputs(), vars, null);
                TestExpectations expect = testCase.expect();
                StepRunStatus expectedStatus = expect.status() == null ? StepRunStatus.SUCCEEDED : expect.status();
                if (prepared.hasErrors()) {
                    if (expectedStatus == StepRunStatus.FAILED) {
                        log(index, "Pre-run checks failed, as expected");
                        return List.of();
                    }
                    return prepared.errors().stream().map(e -> "Pre-run check: " + PreparedStep.describe(e)).toList();
                }
                StepRunResult result = engines.get(prepared.step().engine()).execute(prepared.step(), new ExecutionContext() {
                    @Override
                    public void log(String stream, String line) {
                        logs.add(line);
                        ActiveTestRun.this.log(index, line);
                    }

                    @Override
                    public boolean isCancelled() {
                        return false;
                    }

                    @Override
                    public void onCancel(Runnable action) {
                        // test runs are not cancellable
                    }
                });
                return check(expect, expectedStatus, result, prepared, sandbox, logs);
            } catch (IOException e) {
                return List.of("Sandbox error: " + e.getMessage());
            } finally {
                cleanup(testCase);
                if (sandbox != null) YamlFiles.deleteRecursively(sandbox);
            }
        }

        private List<String> check(TestExpectations e, StepRunStatus expectedStatus, StepRunResult result, PreparedStep prepared,
                                   Path sandbox, List<String> logs) throws IOException {
            List<String> failures = new ArrayList<>();
            if (result.status() != expectedStatus) failures.add("Expected status " + expectedStatus + " but was " + result.status() + " (" + result.message() + ")");
            if (e.exitCode() != null && !e.exitCode().equals(result.exitCode())) failures.add("Expected exit code " + e.exitCode() + " but was " + result.exitCode());
            if (e.fileExists() != null) {
                e.fileExists().stream().filter(f -> !Files.exists(sandbox.resolve(f))).forEach(f -> failures.add("File " + f + " does not exist"));
            }
            if (e.fileContains() != null) {
                for (Map.Entry<String, String> entry : e.fileContains().entrySet()) {
                    Path file = sandbox.resolve(entry.getKey());
                    if (!Files.isRegularFile(file)) failures.add("File " + entry.getKey() + " does not exist");
                    else if (!Files.readString(file).contains(entry.getValue())) failures.add("File " + entry.getKey() + " does not contain '" + entry.getValue() + "'");
                }
            }
            if (Boolean.TRUE.equals(e.syntaxValid())) {
                if (!FileEngine.ID.equals(prepared.step().engine())) {
                    failures.add("syntaxValid only applies to " + FileEngine.ID + " templates");
                } else {
                    Path file = Path.of(String.valueOf(prepared.step().body().get("path")));
                    FileFormat format = FileFormat.from(prepared.step().body().get("format"));
                    formats.validate(format, Files.readString(file), file).stream()
                            .filter(i -> i.severity() == Severity.ERROR)
                            .forEach(i -> failures.add("Syntax: " + PreparedStep.describe(i)));
                }
            }
            if (e.imageExists() != null && !e.imageExists().isBlank() && !docker.imageExists(e.imageExists())) {
                failures.add("Image " + e.imageExists() + " does not exist");
            }
            if (e.containerRunning() != null && !e.containerRunning().isBlank()) {
                boolean running = docker.containerState(e.containerRunning()).map(s -> s[0].equals("running")).orElse(false);
                if (!running) failures.add("Container " + e.containerRunning() + " is not running");
            }
            if (e.http() != null) {
                try {
                    int code = http.send(HttpRequest.newBuilder(URI.create(e.http().url())).timeout(Duration.ofSeconds(10)).GET().build(),
                            HttpResponse.BodyHandlers.discarding()).statusCode();
                    if (code != e.http().status()) failures.add("GET " + e.http().url() + " returned " + code + ", expected " + e.http().status());
                } catch (IOException | IllegalArgumentException ex) {
                    failures.add("GET " + e.http().url() + " failed: " + ex.getMessage());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            if (e.logContains() != null) {
                String all = String.join("\n", logs);
                e.logContains().stream().filter(t -> !all.contains(t)).forEach(t -> failures.add("Output does not contain '" + t + "'"));
            }
            return failures;
        }

        private void cleanup(TemplateTestCase testCase) {
            if (testCase.cleanup() == null || !docker.available()) return;
            if (testCase.cleanup().containers() != null) testCase.cleanup().containers().forEach(c -> docker.run(Duration.ofSeconds(60), "rm", "-f", c));
            if (testCase.cleanup().images() != null) testCase.cleanup().images().forEach(i -> docker.run(Duration.ofSeconds(60), "rmi", "-f", i));
        }

        private void log(int index, String line) {
            sink.tryEmitNext(new TestRunEvent("LOG", Instant.now(), index, null, line));
        }

        TestRunDetail detail() {
            return new TestRunDetail(id, template.name(), version, status, startedAt, finishedAt, List.of(results));
        }
    }

    private static void copy(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!dir.equals(source) && SKIP_COPY.contains(dir.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                Files.createDirectories(target.resolve(source.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path to = target.resolve(source.relativize(file).toString());
                Files.copy(file, to, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }

}
