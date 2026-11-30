package com.akaal.skygemstudios.dev.mundane.engine.command;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.common.process.ShellEnvironment;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code command@1}: runs a shell script in a working directory.
 */
@Component
public class CommandScriptEngine implements TemplateEngine {

    public static final String ID = "command@1";

    private static final List<String> SHELLS = List.of("bash", "sh", "zsh");
    private static final Map<Pattern, String> DANGEROUS = Map.of(
            Pattern.compile("\\brm\\s+-[a-zA-Z]*r[a-zA-Z]*f?[a-zA-Z]*\\s+(/|~|\\$HOME)(\\s|$)"), "Deletes a root or home directory",
            Pattern.compile("(^|[;&|\\s])sudo\\s"), "Uses sudo - the step would wait for a password",
            Pattern.compile("\\bmkfs"), "Formats a file system",
            Pattern.compile(":\\(\\)\\s*\\{"), "Looks like a fork bomb",
            Pattern.compile(">\\s*/dev/(sd|disk)"), "Writes directly to a disk device");
    private static final Map<String, String> TOOL_HINTS = Map.of(
            "mvn", "Install Maven or use the project wrapper ./mvnw",
            "gradle", "Install Gradle or use the project wrapper ./gradlew",
            "npm", "Install Node.js (it ships npm)",
            "node", "Install Node.js",
            "yarn", "Install Yarn (corepack enable)",
            "pnpm", "Install pnpm (corepack enable)",
            "docker", "Install Docker Desktop and make sure it is running",
            "java", "Install a JDK");
    private static final Pattern SYNTAX_LINE = Pattern.compile("(?:line |:)(\\d+):\\s*(.*)");

    private static final EngineDescriptor DESCRIPTOR = new EngineDescriptor(
            ID, "Command Script", 1,
            "Runs one or more shell commands in a working directory.",
            schema(),
            Map.of(
                    "ui:order", List.of("script", "shell", "workingDir", "timeoutSeconds", "successExitCodes", "env"),
                    "script", Map.of("ui:widget", "code", "ui:language", "shell")),
            """
                    ## Command Script

                    Runs a shell script inside a working directory and streams its output live.

                    ### How it works
                    1. Placeholders are filled in: `{{inputName}}` from template inputs, `{{vars.projectDir}}` from pipeline variables.
                       Sections work too: `{{#skipTests}}-DskipTests{{/skipTests}}` is only added when *skipTests* is true.
                    2. The script is written to a temporary file and run with the chosen shell using `-e`, so it stops at the first failing command.
                    3. The step **succeeds** when the exit code is in *Success exit codes* (default `0`). It is stopped after *Timeout* seconds.

                    ### Checks before it runs
                    - Shell syntax (`bash -n`), reported with line numbers.
                    - The working directory exists.
                    - The commands used are installed (on the `PATH`, or executable relative to the working directory).

                    ### Example
                    ```bash
                    ./mvnw clean install -DskipTests={{skipTests}}
                    ```

                    ### Tips
                    - Prefer the project wrapper (`./mvnw`, `./gradlew`) so the right build tool version is used.
                    - Add `set -x` at the top to print each command while debugging.
                    - Keep one responsibility per template - build, package and deploy belong in separate steps.
                    """,
            """
                    name: maven-build
                    engine: command@1
                    description: Build a Maven project
                    category: Build
                    inputs:
                      - name: skipTests
                        type: BOOLEAN
                        defaultValue: true
                        required: false
                    body:
                      shell: bash
                      workingDir: "{{vars.projectDir}}"
                      script: |
                        ./mvnw clean install -DskipTests={{skipTests}}
                      timeoutSeconds: 600
                      successExitCodes: [0]
                    """,
            "Exit code is one of successExitCodes (default 0) and the script finished within timeoutSeconds");

    private static Map<String, Object> schema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("script", Map.of("type", "string", "title", "Script", "minLength", 1,
                "description", "Shell commands, one per line. Use {{input}} and {{vars.name}} placeholders."));
        properties.put("shell", Map.of("type", "string", "title", "Shell", "enum", SHELLS, "default", "bash"));
        properties.put("workingDir", Map.of("type", "string", "title", "Working directory", "minLength", 1,
                "default", "{{vars.projectDir}}", "description", "Absolute path the script runs in"));
        properties.put("env", Map.of("type", "object", "title", "Environment variables",
                "propertyNames", Map.of("pattern", "^[A-Za-z_][A-Za-z0-9_]*$"),
                "additionalProperties", Map.of("type", "string")));
        properties.put("timeoutSeconds", Map.of("type", "integer", "title", "Timeout (seconds)", "minimum", 1, "maximum", 86400, "default", 600));
        properties.put("successExitCodes", Map.of("type", "array", "title", "Success exit codes", "minItems", 1,
                "items", Map.of("type", "integer", "minimum", 0, "maximum", 255), "default", List.of(0)));
        return Map.of("type", "object", "required", List.of("script"), "additionalProperties", false, "properties", properties);
    }

    @Override
    public EngineDescriptor describe() {
        return DESCRIPTOR;
    }

    // ------------------------------------------------------------------ validation

    @Override
    public List<ValidationIssue> validate(TemplateContent content) {
        List<ValidationIssue> issues = new ArrayList<>();
        if (content.body().get("script") instanceof String script) {
            String[] lines = script.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                for (Map.Entry<Pattern, String> danger : DANGEROUS.entrySet()) {
                    if (danger.getKey().matcher(lines[i]).find()) {
                        issues.add(new ValidationIssue(Severity.WARNING, "body.script", i + 1, danger.getValue(),
                                "Double-check this line before publishing"));
                    }
                }
            }
        }
        return issues;
    }

    @Override
    public List<ValidationIssue> validateRendered(RenderedStep step) {
        List<ValidationIssue> issues = new ArrayList<>();
        Settings settings = Settings.of(step.body());

        Path workingDir = null;
        if (settings.workingDir().isBlank()) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.workingDir", null, "Working directory is empty",
                    "Set vars.projectDir or an explicit working directory"));
        } else if (!Path.of(settings.workingDir()).isAbsolute()) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.workingDir", null, "Working directory must be an absolute path: " + settings.workingDir(), null));
        } else if (!Files.isDirectory(Path.of(settings.workingDir()))) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.workingDir", null, "Directory does not exist: " + settings.workingDir(), null));
        } else {
            workingDir = Path.of(settings.workingDir());
        }

        Optional<Path> shell = ShellEnvironment.which(settings.shell());
        if (shell.isEmpty()) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.shell", null, "Shell '" + settings.shell() + "' is not installed", null));
        } else {
            issues.addAll(syntaxCheck(shell.get(), settings.script()));
        }

        for (ScriptInspector.Command command : ScriptInspector.commands(settings.script())) {
            String name = command.name();
            if (name.contains("/")) {
                if (workingDir == null && !name.startsWith("/")) continue;
                Path file = name.startsWith("/") ? Path.of(name) : workingDir.resolve(name).normalize();
                if (!Files.exists(file)) {
                    issues.add(new ValidationIssue(Severity.WARNING, "body.script", command.line(), "'" + name + "' does not exist in " + (name.startsWith("/") ? "/" : workingDir),
                            hintFor(Path.of(name).getFileName().toString())));
                } else if (!Files.isExecutable(file)) {
                    issues.add(new ValidationIssue(Severity.WARNING, "body.script", command.line(), "'" + name + "' is not executable",
                            "Run chmod +x " + name + " in the project"));
                }
            } else if (ShellEnvironment.which(name).isEmpty()) {
                issues.add(new ValidationIssue(Severity.WARNING, "body.script", command.line(), "'" + name + "' was not found on the PATH", hintFor(name)));
            }
        }
        return issues;
    }

    private static String hintFor(String command) {
        return switch (command) {
            case "mvnw" -> "This project has no Maven wrapper - use mvn, or add one with 'mvn wrapper:wrapper'";
            case "gradlew" -> "This project has no Gradle wrapper - use gradle, or add one with 'gradle wrapper'";
            default -> TOOL_HINTS.get(command);
        };
    }

    private List<ValidationIssue> syntaxCheck(Path shell, String script) {
        Path file = null;
        try {
            file = writeScript(script);
            ProcessRunner.Captured result = ProcessRunner.capture(List.of(shell.toString(), "-n", file.toString()), null, Duration.ofSeconds(10));
            if (result.ok() || result.timedOut()) {
                return List.of();
            }
            List<ValidationIssue> issues = new ArrayList<>();
            for (String line : result.output().split("\n")) {
                if (line.isBlank()) continue;
                String cleaned = line.replace(file.toString(), "script");
                Matcher m = SYNTAX_LINE.matcher(cleaned);
                boolean found = m.find();
                Integer lineNo = found ? Integer.valueOf(m.group(1)) : null;
                String message = found ? m.group(2) : cleaned;
                issues.add(new ValidationIssue(Severity.ERROR, "body.script", lineNo, "Shell syntax error: " + message, null));
            }
            return issues;
        } catch (IOException e) {
            return List.of(new ValidationIssue(Severity.WARNING, "body.script", null, "Could not run the syntax check: " + e.getMessage(), null));
        } finally {
            deleteQuietly(file);
        }
    }

    // ------------------------------------------------------------------ execution

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Settings settings = Settings.of(step.body());
        Optional<Path> shell = ShellEnvironment.which(settings.shell());
        if (shell.isEmpty()) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Shell '" + settings.shell() + "' is not installed");
        }
        Path script = null;
        try {
            script = writeScript(settings.script());
            context.log(ExecutionContext.SYSTEM, "$ " + settings.shell() + " -e <script>   (in " + settings.workingDir() + ")");
            ProcessRunner.Outcome outcome = ProcessRunner.stream(List.of(shell.get().toString(), "-e", script.toString()),
                    Path.of(settings.workingDir()), settings.env(), Duration.ofSeconds(settings.timeoutSeconds()), context);
            if (outcome.timedOut()) {
                context.log(ExecutionContext.SYSTEM, "Timed out after " + settings.timeoutSeconds() + "s - process stopped");
                return StepRunResult.of(StepRunStatus.TIMED_OUT, null, "Timed out after " + settings.timeoutSeconds() + " seconds");
            }
            if (outcome.cancelled()) {
                context.log(ExecutionContext.SYSTEM, "Cancelled");
                return StepRunResult.of(StepRunStatus.CANCELLED, outcome.exitCode(), "Cancelled by user");
            }
            int exitCode = outcome.exitCode();
            boolean success = settings.successExitCodes().contains(exitCode);
            context.log(ExecutionContext.SYSTEM, "Exited with code " + exitCode);
            return StepRunResult.of(success ? StepRunStatus.SUCCEEDED : StepRunStatus.FAILED, exitCode,
                    success ? "Exit code " + exitCode : "Exit code " + exitCode + " is not in " + settings.successExitCodes());
        } catch (IOException e) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not start the script: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StepRunResult.of(StepRunStatus.CANCELLED, null, "Interrupted");
        } finally {
            deleteQuietly(script);
        }
    }

    private static Path writeScript(String script) throws IOException {
        Path file = Files.createTempFile("mundane-step-", ".sh");
        Files.writeString(file, script.endsWith("\n") ? script : script + "\n");
        return file;
    }

    private static void deleteQuietly(Path file) {
        if (file == null) return;
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Typed view of a rendered body (defaults already applied). */
    record Settings(String script, String shell, String workingDir, Map<String, String> env, long timeoutSeconds, List<Integer> successExitCodes) {

        static Settings of(Map<String, Object> body) {
            Map<String, String> env = new LinkedHashMap<>();
            if (body.get("env") instanceof Map<?, ?> map) map.forEach((k, v) -> env.put(String.valueOf(k), String.valueOf(v)));
            List<Integer> codes = body.get("successExitCodes") instanceof List<?> list && !list.isEmpty()
                    ? list.stream().map(o -> ((Number) o).intValue()).toList() : List.of(0);
            return new Settings(
                    String.valueOf(body.getOrDefault("script", "")),
                    String.valueOf(body.getOrDefault("shell", "bash")),
                    String.valueOf(body.getOrDefault("workingDir", "")).trim(),
                    env,
                    body.get("timeoutSeconds") instanceof Number n ? n.longValue() : 600,
                    codes);
        }
    }
}
