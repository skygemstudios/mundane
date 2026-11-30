package com.akaal.skygemstudios.dev.mundane.engine.docker;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.akaal.skygemstudios.dev.mundane.engine.docker.DockerEngineSupport.*;

/**
 * {@code compose@1}: runs a {@code docker compose} action on a compose file.
 */
@Component
public class ComposeEngine implements TemplateEngine {

    public static final String ID = "compose@1";
    private static final List<String> ACTIONS = List.of("up", "down", "restart", "stop", "pull", "build");

    private final DockerCli docker;
    private final JsonMapper json = JsonMapper.builder().build();
    private final EngineDescriptor descriptor = new EngineDescriptor(ID, "Compose", 1,
            "Runs docker compose up / down / restart / stop / pull / build and checks the services are running.",
            Map.of("type", "object", "required", List.of("file", "action"), "additionalProperties", false,
                    "properties", props(
                            "file", Map.of("type", "string", "title", "Compose file", "minLength", 1, "default", "{{vars.projectDir}}/docker-compose.yml"),
                            "action", Map.of("type", "string", "title", "Action", "enum", ACTIONS, "default", "up"),
                            "projectName", Map.of("type", "string", "title", "Project name", "description", "Empty = taken from the file / folder"),
                            "build", Map.of("type", "boolean", "title", "Build images on up (--build)", "default", true),
                            "removeVolumes", Map.of("type", "boolean", "title", "Remove volumes on down (-v)", "default", false),
                            "services", Map.of("type", "array", "title", "Only these services", "items", Map.of("type", "string"), "default", List.of()),
                            "timeoutSeconds", Map.of("type", "integer", "title", "Timeout (seconds)", "minimum", 1, "maximum", 86400, "default", 1800))),
            Map.of("ui:order", List.of("file", "action", "projectName", "build", "removeVolumes", "services", "timeoutSeconds")),
            """
                    ## Compose

                    Runs `docker compose -f <file> <action>`. `up` always runs detached (`-d`).

                    ### Checks before it runs
                    - Docker is running and the compose file exists.
                    - `docker compose config` accepts the file.

                    The step **succeeds** when the command exits with 0 - and for `up`, when every service is `running`
                    afterwards (`docker compose ps`).
                    """,
            """
                    name: compose-up
                    engine: compose@1
                    body:
                      file: "{{vars.projectDir}}/docker-compose.yml"
                      action: up
                      build: true
                    """,
            "docker compose exited with 0 (and, for up, all services are running)");

    public ComposeEngine(DockerCli docker) {
        this.docker = docker;
    }

    @Override
    public EngineDescriptor describe() {
        return descriptor;
    }

    @Override
    public List<ValidationIssue> validate(TemplateContent content) {
        return List.of();
    }

    @Override
    public List<ValidationIssue> validateRendered(RenderedStep step) {
        List<ValidationIssue> issues = new ArrayList<>();
        dockerUnavailable(docker).ifPresent(issues::add);
        String file = string(step.body(), "file");
        if (file.isEmpty() || !Path.of(file).isAbsolute()) {
            issues.add(issue(Severity.ERROR, "body.file", "Compose file must be an absolute path: '" + file + "'"));
        } else if (!Files.isRegularFile(Path.of(file))) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.file", null, "Compose file not found: " + file,
                    "Add a File step that writes it before this step"));
        } else if (issues.isEmpty()) {
            ProcessRunner.Captured config = docker.run(Duration.ofSeconds(30), Path.of(file).getParent(), base(step.body(), List.of("config", "-q")));
            if (!config.ok()) {
                config.output().lines().filter(l -> !l.isBlank())
                        .forEach(l -> issues.add(issue(Severity.ERROR, "body.file", "docker compose config: " + l.trim())));
            }
        }
        if (!ACTIONS.contains(string(step.body(), "action"))) {
            issues.add(issue(Severity.ERROR, "body.action", "Unknown action '" + string(step.body(), "action") + "'"));
        }
        return issues;
    }

    private static List<String> base(Map<String, Object> b, List<String> tail) {
        List<String> args = new ArrayList<>(List.of("compose", "-f", string(b, "file")));
        if (!string(b, "projectName").isEmpty()) args.addAll(List.of("-p", string(b, "projectName")));
        args.addAll(tail);
        return args;
    }

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Map<String, Object> b = step.body();
        String action = string(b, "action");
        List<String> tail = new ArrayList<>();
        switch (action) {
            case "up" -> {
                tail.addAll(List.of("up", "-d", "--remove-orphans"));
                if (bool(b, "build")) tail.add("--build");
            }
            case "down" -> {
                tail.add("down");
                if (bool(b, "removeVolumes")) tail.add("-v");
            }
            default -> tail.add(action);
        }
        if (!action.equals("down")) tail.addAll(strings(b, "services"));
        Path dir = Path.of(string(b, "file")).getParent();
        try {
            ProcessRunner.Outcome outcome = docker.stream(base(b, tail), dir, Map.of(),
                    Duration.ofSeconds(integer(b, "timeoutSeconds", 1800)), context);
            StepRunResult failure = result(outcome, "docker compose " + action);
            if (failure != null) return failure;
            if (!action.equals("up")) {
                return StepRunResult.of(StepRunStatus.SUCCEEDED, 0, "docker compose " + action + " finished");
            }
            return verifyRunning(b, dir, context);
        } catch (IOException e) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not start docker: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StepRunResult.of(StepRunStatus.CANCELLED, null, "Interrupted");
        }
    }

    private StepRunResult verifyRunning(Map<String, Object> b, Path dir, ExecutionContext context) {
        ProcessRunner.Captured ps = docker.run(Duration.ofSeconds(30), dir, base(b, List.of("ps", "-a", "--format", "json")));
        List<String> notRunning = new ArrayList<>();
        int total = 0;
        String out = ps.stdout().trim();
        List<JsonNode> services = new ArrayList<>();
        if (out.startsWith("[")) {
            json.readTree(out).forEach(services::add);
        } else {
            out.lines().filter(l -> l.startsWith("{")).forEach(l -> services.add(json.readTree(l)));
        }
        for (JsonNode s : services) {
            total++;
            String name = s.path("Service").asString(s.path("Name").asString("?"));
            String state = s.path("State").asString("");
            String health = s.path("Health").asString("");
            context.log(ExecutionContext.SYSTEM, "  " + name + ": " + state + (health.isEmpty() ? "" : " (" + health + ")"));
            if (!state.equals("running")) notRunning.add(name + " is " + state);
        }
        if (!notRunning.isEmpty()) {
            return StepRunResult.of(StepRunStatus.FAILED, 0, "Not running: " + String.join(", ", notRunning));
        }
        return StepRunResult.of(StepRunStatus.SUCCEEDED, 0, total + " service(s) running");
    }
}
