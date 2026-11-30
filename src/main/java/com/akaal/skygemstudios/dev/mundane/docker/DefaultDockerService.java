package com.akaal.skygemstudios.dev.mundane.docker;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.common.process.ShellEnvironment;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerAction;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerDetails;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerLogLine;
import com.akaal.skygemstudios.dev.mundane.docker.dto.DockerStatusResponse;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ImageInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.PortAvailability;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

@Service
public class DefaultDockerService implements DockerService {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final DockerCli docker;
    private final JsonMapper json = JsonMapper.builder().build();

    public DefaultDockerService(DockerCli docker) {
        this.docker = docker;
    }

    @Override
    public Mono<DockerStatusResponse> status() {
        return blocking(() -> {
            DockerCli.Status s = docker.status();
            return new DockerStatusResponse(s.available(), s.clientVersion(), s.serverVersion(), s.message());
        });
    }

    @Override
    public Flux<ContainerInfo> containers(boolean all) {
        return blockingMany(() -> {
            docker.requireAvailable();
            ProcessRunner.Captured r = all
                    ? docker.run(TIMEOUT, "ps", "-a", "--format", "{{json .}}")
                    : docker.run(TIMEOUT, "ps", "--format", "{{json .}}");
            check(r, "list containers");
            return r.stdout().lines().filter(l -> l.startsWith("{")).map(json::readTree).map(DefaultDockerService::container).toList();
        });
    }

    @Override
    public Mono<ContainerDetails> containerDetails(String id) {
        return blocking(() -> {
            docker.requireAvailable();
            ProcessRunner.Captured r = docker.run(TIMEOUT, "container", "inspect", id);
            check(r, "inspect container " + id);
            JsonNode c = json.readTree(r.stdout()).get(0);
            JsonNode state = c.path("State");
            JsonNode config = c.path("Config");
            List<String> ports = new ArrayList<>();
            c.path("NetworkSettings").path("Ports").properties().forEach(e -> {
                if (e.getValue().isArray() && !e.getValue().isEmpty()) {
                    e.getValue().forEach(b -> ports.add(b.path("HostIp").asString("") + ":" + b.path("HostPort").asString("") + " → " + e.getKey()));
                } else {
                    ports.add(e.getKey() + " (not published)");
                }
            });
            List<String> networks = new ArrayList<>();
            c.path("NetworkSettings").path("Networks").properties().forEach(e ->
                    networks.add(e.getKey() + (e.getValue().path("IPAddress").asString("").isEmpty() ? "" : " (" + e.getValue().path("IPAddress").asString("") + ")")));
            List<String> mounts = new ArrayList<>();
            c.path("Mounts").forEach(m -> mounts.add(m.path("Source").asString(m.path("Name").asString("")) + " → " + m.path("Destination").asString("")));
            List<String> envNames = new ArrayList<>();
            config.path("Env").forEach(e -> envNames.add(e.asString("").split("=", 2)[0]));
            Map<String, String> labels = new LinkedHashMap<>();
            config.path("Labels").properties().forEach(e -> labels.put(e.getKey(), e.getValue().asString("")));
            List<String> cmd = new ArrayList<>();
            config.path("Entrypoint").forEach(x -> cmd.add(x.asString("")));
            config.path("Cmd").forEach(x -> cmd.add(x.asString("")));
            String health = state.path("Health").path("Status").asString("");
            return new ContainerDetails(c.path("Id").asString("").substring(0, Math.min(12, c.path("Id").asString("").length())),
                    c.path("Name").asString("").replaceFirst("^/", ""), config.path("Image").asString(""),
                    state.path("Status").asString(""), health.isEmpty() ? null : health,
                    state.path("ExitCode").isMissingNode() ? null : state.path("ExitCode").asInt(),
                    c.path("Created").asString(""), state.path("StartedAt").asString(""), state.path("FinishedAt").asString(""),
                    c.path("HostConfig").path("RestartPolicy").path("Name").asString(""), c.path("RestartCount").asInt(0),
                    String.join(" ", cmd), ports, networks, mounts, envNames, labels);
        });
    }

    @Override
    public Mono<ContainerInfo> containerAction(String id, ContainerAction action) {
        return blocking(() -> {
            docker.requireAvailable();
            check(docker.run(TIMEOUT, action.name().toLowerCase(), id), action.name().toLowerCase() + " container " + id);
            ProcessRunner.Captured r = docker.run(TIMEOUT, "ps", "-a", "--filter", "id=" + id, "--format", "{{json .}}");
            if (r.stdout().isBlank()) r = docker.run(TIMEOUT, "ps", "-a", "--filter", "name=^" + id + "$", "--format", "{{json .}}");
            return r.stdout().lines().filter(l -> l.startsWith("{")).findFirst().map(json::readTree).map(DefaultDockerService::container)
                    .orElseThrow(() -> new ResourceNotFoundException("Container", id));
        });
    }

    @Override
    public Mono<Void> removeContainer(String id) {
        return blocking(() -> {
            docker.requireAvailable();
            check(docker.run(TIMEOUT, "rm", "-f", id), "remove container " + id);
            return true;
        }).then();
    }

    @Override
    public Flux<ContainerLogLine> logs(String id) {
        return Mono.fromCallable(() -> {
                    docker.requireAvailable();
                    if (!docker.containerExists(id)) throw new ResourceNotFoundException("Container", id);
                    return id;
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(c -> Flux.<ContainerLogLine>create(sink -> {
                    try {
                        ProcessBuilder builder = new ProcessBuilder(docker.command(List.of("logs", "-f", "--timestamps", "--tail", "500", c)))
                                .redirectErrorStream(true);
                        ShellEnvironment.apply(builder.environment());
                        Process process = builder.start();
                        process.getOutputStream().close();
                        sink.onDispose(() -> ProcessRunner.stop(process));
                        Thread.ofVirtual().start(() -> {
                            ProcessRunner.pump(process.getInputStream(), line -> sink.next(logLine(line)));
                            sink.complete();
                        });
                    } catch (IOException e) {
                        sink.error(new UncheckedIOException(e));
                    }
                }));
    }

    @Override
    public Flux<ImageInfo> images() {
        return blockingMany(() -> {
            docker.requireAvailable();
            ProcessRunner.Captured r = docker.run(TIMEOUT, "images", "--format", "{{json .}}");
            check(r, "list images");
            return r.stdout().lines().filter(l -> l.startsWith("{")).map(json::readTree)
                    .map(n -> new ImageInfo(text(n, "ID"), text(n, "Repository"), text(n, "Tag"), text(n, "Size"), text(n, "CreatedSince")))
                    .toList();
        });
    }

    @Override
    public Mono<Void> removeImage(String id) {
        return blocking(() -> {
            docker.requireAvailable();
            check(docker.run(TIMEOUT, "rmi", id), "remove image " + id);
            return true;
        }).then();
    }

    @Override
    public Mono<PortAvailability> portAvailable(int port) {
        return blocking(() -> {
            try (ServerSocket socket = new ServerSocket()) {
                socket.bind(new InetSocketAddress("0.0.0.0", port));
                return new PortAvailability(port, true);
            } catch (IOException e) {
                return new PortAvailability(port, false);
            }
        });
    }

    // ------------------------------------------------------------------

    private static void check(ProcessRunner.Captured r, String what) {
        if (r.ok()) return;
        String message = r.output();
        if (message.contains("No such container") || message.contains("No such image") || message.contains("No such object")) {
            throw new ResourceNotFoundException("Docker object", what.replaceAll("^\\w+( \\w+)? ", ""));
        }
        throw new ResourceConflictException("Could not " + what + ": " + (message.isBlank() ? "exit code " + r.exitCode() : message));
    }

    /** "2026-11-28T07:01:02.123456789Z message" -> timestamp + message. */
    private static ContainerLogLine logLine(String raw) {
        int space = raw.indexOf(' ');
        if (space > 19 && raw.charAt(4) == '-' && raw.charAt(10) == 'T') {
            return new ContainerLogLine(raw.substring(0, space), raw.substring(space + 1));
        }
        return new ContainerLogLine(null, raw);
    }

    private static ContainerInfo container(JsonNode n) {
        Map<String, String> labels = labels(text(n, "Labels"));
        return new ContainerInfo(text(n, "ID"), text(n, "Names"), text(n, "Image"), text(n, "State"), text(n, "Status"),
                text(n, "Ports"), text(n, "CreatedAt"), labels.get("com.docker.compose.project"), labels.get("com.docker.compose.service"),
                text(n, "Networks"));
    }

    /** "a=1,b=2" (docker ps format) -> map. */
    private static Map<String, String> labels(String raw) {
        Map<String, String> labels = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) return labels;
        for (String pair : raw.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) labels.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return labels;
    }

    private static String text(JsonNode n, String field) {
        return n.path(field).asString("");
    }

    private static <T> Mono<T> blocking(Callable<T> work) {
        return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());
    }

    private static <T> Flux<T> blockingMany(Callable<List<T>> work) {
        return blocking(work).flatMapMany(Flux::fromIterable);
    }
}
