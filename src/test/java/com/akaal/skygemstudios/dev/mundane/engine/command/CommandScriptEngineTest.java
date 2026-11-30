package com.akaal.skygemstudios.dev.mundane.engine.command;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class CommandScriptEngineTest {

    @TempDir
    Path dir;

    private final CommandScriptEngine engine = new CommandScriptEngine();

    private RenderedStep step(String script, Object... extra) {
        Map<String, Object> body = new LinkedHashMap<>(Map.of("script", script, "shell", "bash",
                "workingDir", dir.toString(), "timeoutSeconds", 30, "successExitCodes", List.of(0)));
        for (int i = 0; i < extra.length; i += 2) body.put((String) extra[i], extra[i + 1]);
        return new RenderedStep(CommandScriptEngine.ID, body);
    }

    @Test
    void runsScriptInWorkingDirAndStreamsOutput() {
        TestContext ctx = new TestContext();
        StepRunResult result = engine.execute(step("echo hello\npwd\necho oops >&2", "env", Map.of("GREETING", "hi")), ctx);
        assertThat(result.status()).isEqualTo(StepRunStatus.SUCCEEDED);
        assertThat(result.exitCode()).isZero();
        assertThat(ctx.lines("stdout")).contains("hello").anySatisfy(l -> assertThat(l).endsWith(dir.getFileName().toString()));
        assertThat(ctx.lines("stderr")).containsExactly("oops");
    }

    @Test
    void environmentVariablesArePassed() {
        TestContext ctx = new TestContext();
        engine.execute(step("echo $GREETING", "env", Map.of("GREETING", "hi there")), ctx);
        assertThat(ctx.lines("stdout")).containsExactly("hi there");
    }

    @Test
    void stopsAtFirstFailingCommand() {
        TestContext ctx = new TestContext();
        StepRunResult result = engine.execute(step("echo one\nexit 3\necho never"), ctx);
        assertThat(result.status()).isEqualTo(StepRunStatus.FAILED);
        assertThat(result.exitCode()).isEqualTo(3);
        assertThat(ctx.lines("stdout")).containsExactly("one");
    }

    @Test
    void customSuccessExitCodes() {
        StepRunResult result = engine.execute(step("exit 3", "successExitCodes", List.of(0, 3)), new TestContext());
        assertThat(result.status()).isEqualTo(StepRunStatus.SUCCEEDED);
    }

    @Test
    void timesOut() {
        long start = System.nanoTime();
        StepRunResult result = engine.execute(step("sleep 20", "timeoutSeconds", 1), new TestContext());
        assertThat(result.status()).isEqualTo(StepRunStatus.TIMED_OUT);
        assertThat(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start)).isLessThan(10);
    }

    @Test
    void canBeCancelled() throws Exception {
        TestContext ctx = new TestContext();
        CompletableFuture<StepRunResult> running = CompletableFuture.supplyAsync(() -> engine.execute(step("echo started\nsleep 20"), ctx));
        while (!ctx.lines("stdout").contains("started")) Thread.sleep(50);
        ctx.cancel();
        StepRunResult result = running.get(10, TimeUnit.SECONDS);
        assertThat(result.status()).isEqualTo(StepRunStatus.CANCELLED);
    }

    @Test
    void syntaxErrorsAreReportedWithLine() {
        List<ValidationIssue> issues = engine.validateRendered(step("echo ok\necho \"unterminated\nif true; then\n"));
        assertThat(issues).anySatisfy(i -> {
            assertThat(i.severity()).isEqualTo(Severity.ERROR);
            assertThat(i.message()).startsWith("Shell syntax error");
            assertThat(i.line()).isNotNull();
        });
    }

    @Test
    void missingWorkingDirIsAnError() {
        List<ValidationIssue> issues = engine.validateRendered(step("echo hi", "workingDir", dir.resolve("missing").toString()));
        assertThat(issues).anySatisfy(i -> assertThat(i.field()).isEqualTo("body.workingDir"));
        assertThat(engine.validateRendered(step("echo hi", "workingDir", "relative/path")))
                .anySatisfy(i -> assertThat(i.message()).contains("absolute"));
    }

    @Test
    void missingToolsAreWarnings() {
        List<ValidationIssue> issues = engine.validateRendered(step("definitely-not-a-real-tool-xyz --help\n./mvnw package\nls"));
        assertThat(issues).filteredOn(i -> i.severity() == Severity.WARNING)
                .extracting(ValidationIssue::line).containsExactly(1, 2);
        assertThat(issues).noneMatch(i -> i.severity() == Severity.ERROR);
    }

    @Test
    void validScriptHasNoIssues() {
        assertThat(engine.validateRendered(step("if [ -x ./mvnw ]; then MVN=./mvnw; else MVN=mvn; fi\necho $MVN\nJAR=$(ls target/*.jar | head -n 1)"))).isEmpty();
    }

    static final class TestContext implements ExecutionContext {
        private final List<String[]> lines = new CopyOnWriteArrayList<>();
        private final List<Runnable> onCancel = new CopyOnWriteArrayList<>();
        private volatile boolean cancelled;

        @Override
        public void log(String stream, String line) {
            lines.add(new String[]{stream, line});
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void onCancel(Runnable action) {
            onCancel.add(action);
        }

        void cancel() {
            cancelled = true;
            onCancel.forEach(Runnable::run);
        }

        List<String> lines(String stream) {
            List<String> out = new ArrayList<>();
            lines.stream().filter(l -> l[0].equals(stream)).forEach(l -> out.add(l[1]));
            return out;
        }
    }
}
