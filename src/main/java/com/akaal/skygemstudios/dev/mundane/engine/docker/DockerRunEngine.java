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

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;

import static com.akaal.skygemstudios.dev.mundane.engine.docker.DockerEngineSupport.*;

/**
 * {@code docker-run@1}: starts a container and verifies it keeps running.
 */
@Component
public class DockerRunEngine implements TemplateEngine {

    public static final String ID = "docker-run@1";
    private static final List<String> RESTART = List.of("no", "always", "unless-stopped", "on-failure");

    private final DockerCli docker;
    private final EngineDescriptor descriptor = new EngineDescriptor(ID, "Docker Run", 1,
            "Starts a container from an image (replacing an older one with the same name) and checks it stays up.",
            Map.of("type", "object", "required", List.of("image", "name"), "additionalProperties", false,
                    "properties", props(
                            "image", Map.of("type", "string", "title", "Image", "minLength", 1, "default", "{{vars.appName}}:latest"),
                            "name", Map.of("type", "string", "title", "Container name", "minLength", 1, "default", "{{vars.appName}}"),
                            "ports", Map.of("type", "array", "title", "Ports (host:container)", "items", Map.of("type", "string"),
                                    "default", List.of("{{vars.port}}:{{vars.port}}")),
                            "env", Map.of("type", "object", "title", "Environment variables", "additionalProperties", Map.of("type", "string")),
                            "volumes", Map.of("type", "array", "title", "Volumes (host:container)", "items", Map.of("type", "string"), "default", List.of()),
                            "network", Map.of("type", "string", "title", "Network", "description", "Docker network to join (empty = default bridge)"),
                            "restart", Map.of("type", "string", "title", "Restart policy", "enum", RESTART, "default", "unless-stopped"),
                            "replaceExisting", Map.of("type", "boolean", "title", "Replace an existing container with the same name", "default", true),
                            "stopPortHolders", Map.of("type", "boolean", "title", "Stop other containers already using these ports",
                                    "description", "They are stopped, not removed - restart them from Containers. Other programs are never stopped.", "default", true),
                            "extraArgs", Map.of("type", "array", "title", "Extra docker run arguments", "items", Map.of("type", "string"), "default", List.of()),
                            "verifySeconds", Map.of("type", "integer", "title", "Seconds the container must stay up", "minimum", 0, "maximum", 300, "default", 5))),
            Map.of("ui:order", List.of("image", "name", "ports", "env", "volumes", "network", "restart", "replaceExisting", "stopPortHolders", "verifySeconds", "extraArgs")),
            """
                    ## Docker Run

                    Runs `docker run -d --name <name> -p <ports> ... <image>`.

                    ### Behaviour
                    - With *Replace existing* on, a container with the same name is removed first (`docker rm -f`).
                    - With *Stop other containers* on (default), a different container that already publishes one of the ports
                      (e.g. an older deployment under another name) is stopped first - it is kept, so it can be started again.
                      A port held by anything that is not a container fails the step, naming the program and suggesting free ports.
                    - After starting, the container must still be running after *verifySeconds* - this catches apps that crash on start.
                      When it is not, the last 50 log lines are shown.

                    ### Checks before it runs
                    - Docker is running, the container name and port mappings are valid.
                    - Host ports are free (unless the container being replaced holds them).

                    ### Tip
                    Follow it with a *Check* step that calls the app over HTTP.
                    """,
            """
                    name: docker-run
                    engine: docker-run@1
                    inputs:
                      - name: containerPort
                        type: PORT
                        defaultValue: 8080
                    body:
                      image: "{{vars.appName}}:latest"
                      name: "{{vars.appName}}"
                      ports: ["{{vars.port}}:{{containerPort}}"]
                    """,
            "The container started and is still running after verifySeconds");

    public DockerRunEngine(DockerCli docker) {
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
        Optional<ValidationIssue> unavailable = dockerUnavailable(docker);
        unavailable.ifPresent(issues::add);
        Map<String, Object> b = step.body();
        String name = string(b, "name");
        if (!CONTAINER_NAME.matcher(name).matches()) {
            issues.add(issue(Severity.ERROR, "body.name", "Invalid container name '" + name + "'"));
        }
        if (string(b, "image").isEmpty()) issues.add(issue(Severity.ERROR, "body.image", "Image is empty"));
        boolean replacing = bool(b, "replaceExisting") && unavailable.isEmpty() && docker.containerExists(name);
        for (String port : strings(b, "ports")) {
            Matcher m = PORT_MAPPING.matcher(port);
            if (!m.matches()) {
                issues.add(issue(Severity.ERROR, "body.ports", "Invalid port mapping '" + port + "' (use host:container, e.g. 8080:8080)"));
                continue;
            }
            int host = Integer.parseInt(m.group(3));
            if (host < 1 || host > 65535 || Integer.parseInt(m.group(4)) > 65535) {
                issues.add(issue(Severity.ERROR, "body.ports", "Port out of range in '" + port + "'"));
            } else if (!portFree(host) || !portFreeOnLoopback(host)) {
                issues.add(portIssue(host, name, replacing, stopPortHolders(b) && unavailable.isEmpty()));
            }
        }
        map(b, "env").keySet().stream().filter(k -> !ENV_KEY.matcher(k).matches())
                .forEach(k -> issues.add(issue(Severity.ERROR, "body.env", "Invalid environment variable name '" + k + "'")));
        strings(b, "volumes").stream().filter(v -> !v.contains(":"))
                .forEach(v -> issues.add(issue(Severity.ERROR, "body.volumes", "Volume '" + v + "' must look like host-path:container-path")));
        String restart = string(b, "restart");
        if (!restart.isEmpty() && !RESTART.contains(restart)) {
            issues.add(issue(Severity.ERROR, "body.restart", "Unknown restart policy '" + restart + "'"));
        }
        return issues;
    }

    /** Who holds a host port, and what this step will do about it. */
    private ValidationIssue portIssue(int port, String name, boolean replacing, boolean stopHolders) {
        List<String[]> publishing = containersPublishing(port);
        List<String[]> holders = publishing.stream().filter(c -> !c[1].equals(name)).toList();
        boolean ownContainer = publishing.stream().anyMatch(c -> c[1].equals(name));
        if (holders.isEmpty() && ownContainer && replacing) {
            return issue(Severity.WARNING, "body.ports", "Port " + port + " is in use - it is freed when the existing container '" + name + "' is replaced");
        }
        if (!holders.isEmpty()) {
            String who = holders.stream().map(c -> "'" + c[1] + "' (" + c[2] + ")").reduce((x, y) -> x + ", " + y).orElse("");
            return stopHolders
                    ? issue(Severity.WARNING, "body.ports", "Port " + port + " is used by container " + who + " - it will be stopped first (kept, not removed)")
                    : new ValidationIssue(Severity.ERROR, "body.ports", null, "Port " + port + " is used by container " + who,
                    "Stop it on the Containers page, turn on 'Stop other containers already using these ports', or use " + freePorts(port));
        }
        return new ValidationIssue(Severity.ERROR, "body.ports", null, "Port " + port + " is used by " + processOn(port).orElse("another program on this machine"),
                "It is not a Docker container, so Mundane leaves it alone - stop it yourself, or use " + freePorts(port));
    }

    /** Running containers publishing this host port: [id, name, image]. */
    private List<String[]> containersPublishing(int port) {
        ProcessRunner.Captured out = docker.run(Duration.ofSeconds(15), "ps", "--filter", "publish=" + port, "--format", "{{.ID}}\t{{.Names}}\t{{.Image}}");
        if (!out.ok()) return List.of();
        return out.stdout().lines().map(l -> l.split("\t")).filter(a -> a.length == 3).toList();
    }

    /** "java (pid 32865)" for the process listening on the port, when lsof can tell. */
    private static Optional<String> processOn(int port) {
        ProcessRunner.Captured out = ProcessRunner.capture(List.of("lsof", "-nP", "-iTCP:" + port, "-sTCP:LISTEN", "-Fpc"), null, Duration.ofSeconds(5));
        String pid = null;
        String command = null;
        for (String line : out.stdout().lines().toList()) {
            if (line.startsWith("p") && pid == null) pid = line.substring(1);
            else if (line.startsWith("c") && command == null) command = line.substring(1);
        }
        return pid == null ? Optional.empty() : Optional.of((command == null ? "a program" : command) + " (pid " + pid + ")");
    }

    /** "a free port such as 9199 or 9200". */
    private static String freePorts(int near) {
        List<Integer> free = new ArrayList<>();
        for (int p = near + 1; p < Math.min(near + 200, 65536) && free.size() < 2; p++) if (portFree(p)) free.add(p);
        return free.isEmpty() ? "another port" : "a free port such as " + free.stream().map(String::valueOf).reduce((x, y) -> x + " or " + y).orElse("");
    }

    /** Polls until the port is free or the timeout passes. Returns false only when the step was cancelled meanwhile. */
    private static boolean waitForPort(int port, Duration timeout, ExecutionContext context) {
        long end = System.nanoTime() + timeout.toNanos();
        boolean announced = false;
        while (!(portFree(port) && portFreeOnLoopback(port)) && System.nanoTime() < end) {
            if (!announced) {
                context.log(ExecutionContext.SYSTEM, "Waiting for Docker to release port " + port + "...");
                announced = true;
            }
            if (!ProcessRunner.sleep(Duration.ofMillis(250), context)) return false;
        }
        return true;
    }

    /** A program listening on 127.0.0.1 only would shadow the container for localhost - Docker itself binds 0.0.0.0. */
    private static boolean portFreeOnLoopback(int port) {
        try (java.net.ServerSocket socket = new java.net.ServerSocket()) {
            socket.setReuseAddress(false);
            socket.bind(new java.net.InetSocketAddress("127.0.0.1", port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean stopPortHolders(Map<String, Object> b) {
        Object v = b.get("stopPortHolders");
        return v == null || bool(b, "stopPortHolders");
    }

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Map<String, Object> b = step.body();
        String name = string(b, "name");
        try {
            boolean freedSomething = false;
            if (bool(b, "replaceExisting") && docker.containerExists(name)) {
                context.log(ExecutionContext.SYSTEM, "Removing existing container " + name);
                docker.run(Duration.ofSeconds(60), "rm", "-f", name);
                freedSomething = true;
            }
            if (stopPortHolders(b)) {
                for (String port : strings(b, "ports")) {
                    Matcher m = PORT_MAPPING.matcher(port);
                    if (!m.matches()) continue;
                    int host = Integer.parseInt(m.group(3));
                    for (String[] holder : containersPublishing(host)) {
                        if (holder[1].equals(name)) continue;
                        context.log(ExecutionContext.SYSTEM, "Port " + host + " is used by container " + holder[1] + " (" + holder[2]
                                + ") - stopping it (it is kept; start it again from Containers if you need it)");
                        ProcessRunner.Captured stopped = docker.run(Duration.ofSeconds(60), "stop", holder[0]);
                        if (!stopped.ok()) {
                            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not stop container " + holder[1] + " that uses port " + host);
                        }
                        freedSomething = true;
                    }
                }
            }
            // anything still holding a port is not ours to stop - fail instead of starting a container nobody can reach
            for (String port : strings(b, "ports")) {
                Matcher m = PORT_MAPPING.matcher(port);
                if (!m.matches()) continue;
                int host = Integer.parseInt(m.group(3));
                // Docker Desktop releases a host port a moment after docker rm / stop returns
                if (freedSomething && !waitForPort(host, Duration.ofSeconds(15), context)) {
                    return StepRunResult.of(StepRunStatus.CANCELLED, null, "Cancelled by user");
                }
                if (!portFree(host) || !portFreeOnLoopback(host)) {
                    ValidationIssue why = portIssue(host, name, false, false);
                    context.log(ExecutionContext.STDERR, why.message());
                    if (why.hint() != null) context.log(ExecutionContext.STDERR, why.hint());
                    return StepRunResult.of(StepRunStatus.FAILED, null, why.message());
                }
            }
            List<String> args = new ArrayList<>(List.of("run", "-d", "--name", name));
            strings(b, "ports").forEach(p -> args.addAll(List.of("-p", p)));
            map(b, "env").forEach((k, v) -> args.addAll(List.of("-e", k + "=" + v)));
            strings(b, "volumes").forEach(v -> args.addAll(List.of("-v", v)));
            if (!string(b, "network").isEmpty()) args.addAll(List.of("--network", string(b, "network")));
            if (!string(b, "restart").isEmpty()) args.addAll(List.of("--restart", string(b, "restart")));
            args.addAll(strings(b, "extraArgs"));
            args.add(string(b, "image"));

            ProcessRunner.Outcome outcome = docker.stream(args, null, Map.of(), Duration.ofMinutes(10), context);
            StepRunResult failure = result(outcome, "docker run");
            if (failure != null) return failure;

            int verify = integer(b, "verifySeconds", 5);
            if (verify > 0) {
                context.log(ExecutionContext.SYSTEM, "Waiting " + verify + "s to make sure the container stays up...");
                if (!ProcessRunner.sleep(Duration.ofSeconds(verify), context)) {
                    return StepRunResult.of(StepRunStatus.CANCELLED, null, "Cancelled by user");
                }
            }
            Optional<String[]> state = docker.containerState(name);
            if (state.isPresent() && state.get()[0].equals("running")) {
                ProcessRunner.Captured ports = docker.run(Duration.ofSeconds(10), "port", name);
                context.log(ExecutionContext.SYSTEM, "Container " + name + " is running" + (ports.stdout().isBlank() ? "" : " - " + ports.stdout().trim().replace("\n", ", ")));
                return StepRunResult.of(StepRunStatus.SUCCEEDED, 0, "Container " + name + " is running");
            }
            context.log(ExecutionContext.SYSTEM, "Container " + name + " is not running (" + state.map(s -> String.join(" ", s)).orElse("missing") + "). Last log lines:");
            ProcessRunner.Captured logs = docker.run(Duration.ofSeconds(15), "logs", "--tail", "50", name);
            logs.output().lines().forEach(l -> context.log(ExecutionContext.STDERR, l));
            // with a restart policy the container would crash and restart forever - stop it, keeping it for inspection
            docker.run(Duration.ofSeconds(30), "stop", name);
            context.log(ExecutionContext.SYSTEM, "Stopped " + name + " so it does not keep restarting (it is kept - see Containers for its logs)");
            return StepRunResult.of(StepRunStatus.FAILED, null, "Container " + name + " stopped right after starting");
        } catch (IOException e) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not start docker: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StepRunResult.of(StepRunStatus.CANCELLED, null, "Interrupted");
        }
    }
}
