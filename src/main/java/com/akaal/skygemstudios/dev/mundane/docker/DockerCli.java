package com.akaal.skygemstudios.dev.mundane.docker;

import com.akaal.skygemstudios.dev.mundane.common.exception.ServiceUnavailableException;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.common.process.ShellEnvironment;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thin wrapper over the {@code docker} CLI. Using the CLI (not the Engine API) keeps behaviour identical to what
 * users run in a terminal, including credential helpers, contexts and {@code docker compose}.
 */
@Component
public class DockerCli {

    private static final Duration STATUS_TTL = Duration.ofSeconds(5);

    private volatile Status cachedStatus;
    private volatile long cachedAt;

    public record Status(boolean available, String clientVersion, String serverVersion, String message) {
    }

    public Optional<Path> binary() {
        return ShellEnvironment.which("docker");
    }

    /** Client and daemon status, cached for a few seconds. */
    public Status status() {
        Status s = cachedStatus;
        if (s != null && System.nanoTime() - cachedAt < STATUS_TTL.toNanos()) {
            return s;
        }
        Optional<Path> docker = binary();
        if (docker.isEmpty()) {
            s = new Status(false, null, null, "The docker CLI is not installed");
        } else {
            ProcessRunner.Captured result = ProcessRunner.capture(
                    List.of(docker.get().toString(), "version", "--format", "{{.Client.Version}}|{{.Server.Version}}"),
                    null, Duration.ofSeconds(8));
            String[] parts = result.stdout().trim().split("\\|", -1);
            String client = parts.length > 0 && !parts[0].isBlank() ? parts[0] : null;
            String server = parts.length > 1 && !parts[1].isBlank() ? parts[1] : null;
            s = result.ok() && server != null
                    ? new Status(true, client, server, "Docker is running")
                    : new Status(false, client, null, "The Docker daemon is not running (start Docker Desktop)");
        }
        cachedStatus = s;
        cachedAt = System.nanoTime();
        return s;
    }

    public boolean available() {
        return status().available();
    }

    public void requireAvailable() {
        Status s = status();
        if (!s.available()) throw new ServiceUnavailableException(s.message());
    }

    public List<String> command(List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(binary().map(Path::toString).orElse("docker"));
        command.addAll(args);
        return command;
    }

    public ProcessRunner.Captured run(Duration timeout, String... args) {
        return ProcessRunner.capture(command(List.of(args)), null, timeout);
    }

    public ProcessRunner.Captured run(Duration timeout, Path workingDir, List<String> args) {
        return ProcessRunner.capture(command(args), workingDir, timeout);
    }

    public ProcessRunner.Outcome stream(List<String> args, Path workingDir, Map<String, String> env, Duration timeout,
                                        ExecutionContext context) throws IOException, InterruptedException {
        context.log(ExecutionContext.SYSTEM, "$ docker " + String.join(" ", args));
        return ProcessRunner.stream(command(args), workingDir, env, timeout, context);
    }

    public boolean imageExists(String image) {
        return run(Duration.ofSeconds(15), "image", "inspect", "--format", "{{.Id}}", image).ok();
    }

    public boolean containerExists(String name) {
        return run(Duration.ofSeconds(15), "container", "inspect", "--format", "{{.Id}}", name).ok();
    }

    /** {@code running}, {@code exited}... plus health ({@code healthy}, {@code starting}) when the image defines one. */
    public Optional<String[]> containerState(String name) {
        ProcessRunner.Captured r = run(Duration.ofSeconds(15), "container", "inspect", "--format",
                "{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}} {{.State.ExitCode}}", name);
        return r.ok() ? Optional.of(r.stdout().trim().split("\\s+")) : Optional.empty();
    }
}
