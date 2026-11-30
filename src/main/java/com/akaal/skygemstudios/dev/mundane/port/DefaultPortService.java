package com.akaal.skygemstudios.dev.mundane.port;

import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.port.dto.PortStatus;
import com.akaal.skygemstudios.dev.mundane.project.core.ProjectRepository;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDefinition;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DefaultPortService implements PortService {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Pattern HOST_PORT = Pattern.compile(":(\\d+)->");
    private static final Pattern PORT_VARIABLE = Pattern.compile("(?i).*port$");

    private final DockerCli docker;
    private final ProjectRepository projects;
    private final JsonMapper json = JsonMapper.builder().build();

    public DefaultPortService(DockerCli docker, ProjectRepository projects) {
        this.docker = docker;
        this.projects = projects;
    }

    private record Taken(String usedBy, String kind) {
    }

    @Override
    public Mono<PortStatus> check(int port, String projectId) {
        return Mono.fromCallable(() -> status(port, takenPorts(projectId))).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<PortStatus> suggest(int near, int count, String projectId) {
        return Mono.fromCallable(() -> {
            Map<Integer, Taken> taken = takenPorts(projectId);
            List<PortStatus> free = new ArrayList<>();
            for (int port = Math.max(1024, near); port <= 65535 && free.size() < count; port++) {
                PortStatus s = status(port, taken);
                if (s.available()) free.add(s);
            }
            return free;
        }).subscribeOn(Schedulers.boundedElastic()).flatMapMany(Flux::fromIterable);
    }

    private PortStatus status(int port, Map<Integer, Taken> taken) {
        Taken t = taken.get(port);
        if (t != null && "SELF".equals(t.kind())) return new PortStatus(port, true, t.usedBy(), "SELF");
        if (t != null) return new PortStatus(port, false, t.usedBy(), t.kind());
        if (!bindable(port)) return new PortStatus(port, false, "another program", "PROCESS");
        return new PortStatus(port, true, null, null);
    }

    /** Listening processes, published container ports and other projects' port values. */
    private Map<Integer, Taken> takenPorts(String projectId) {
        Map<Integer, Taken> taken = new HashMap<>();
        for (ProjectDefinition p : projects.all()) {
            if (p.id().equals(projectId) || p.variables() == null) continue;
            p.variables().forEach((name, value) -> {
                if (PORT_VARIABLE.matcher(name).matches()) {
                    try {
                        taken.putIfAbsent(Integer.parseInt(value.trim()), new Taken("project " + p.name() + " (" + name + ")", "PROJECT"));
                    } catch (NumberFormatException ignored) {
                        // placeholder or invalid value
                    }
                }
            });
        }
        // containers named after the project's appName are its own - a deploy replaces them, so their ports stay usable
        String ownPrefix = projectId == null ? null : projects.find(projectId)
                .map(p -> p.variables() == null ? null : p.variables().get("appName")).filter(a -> !a.isBlank()).orElse(null);
        if (docker.available()) {
            ProcessRunner.Captured r = docker.run(TIMEOUT, "ps", "--format", "{{json .}}");
            r.stdout().lines().filter(l -> l.startsWith("{")).map(json::readTree).forEach(n -> {
                String name = n.path("Names").asString("");
                boolean own = ownPrefix != null && (name.equals(ownPrefix) || name.startsWith(ownPrefix + "-"));
                Matcher m = HOST_PORT.matcher(n.path("Ports").asString(""));
                while (m.find()) taken.put(Integer.parseInt(m.group(1)), own
                        ? new Taken("this project's container " + name + " (replaced on deploy)", "SELF")
                        : new Taken("container " + name, "CONTAINER"));
            });
        }
        ProcessRunner.Captured lsof = ProcessRunner.capture(List.of("lsof", "-nP", "-iTCP", "-sTCP:LISTEN", "-F", "pcn"), null, TIMEOUT);
        int pid = -1;
        String cmd = "";
        for (String line : lsof.stdout().split("\n")) {
            if (line.isEmpty()) continue;
            switch (line.charAt(0)) {
                case 'p' -> pid = Integer.parseInt(line.substring(1));
                case 'c' -> cmd = line.substring(1);
                case 'n' -> {
                    try {
                        int port = Integer.parseInt(line.substring(line.lastIndexOf(':') + 1));
                        boolean dockerForwarder = cmd.startsWith("com.docke") || cmd.startsWith("vpnkit") || cmd.startsWith("docker");
                        if (!dockerForwarder) taken.putIfAbsent(port, new Taken(cmd + " (pid " + pid + ")", "PROCESS"));
                    } catch (NumberFormatException ignored) {
                        // not a port
                    }
                }
                default -> {
                }
            }
        }
        return taken;
    }

    private static boolean bindable(int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(false);
            socket.bind(new InetSocketAddress("0.0.0.0", port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
