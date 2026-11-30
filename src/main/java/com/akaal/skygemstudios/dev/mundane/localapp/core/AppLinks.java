package com.akaal.skygemstudios.dev.mundane.localapp.core;

import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.AppLink;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out which running apps talk to which, from evidence that is cheap to read:
 * <ul>
 *   <li>nginx {@code proxy_pass} inside containers (e.g. a React image forwarding /api/ to a backend)</li>
 *   <li>URLs in a container's environment (e.g. {@code SPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/app})</li>
 *   <li>dev-server proxies of local frontends (Vite {@code server.proxy}, Create React App {@code "proxy"})</li>
 *   <li>URLs in a local Spring app's application.properties / .yml</li>
 *   <li>open TCP connections between local processes right now</li>
 * </ul>
 */
final class AppLinks {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "0.0.0.0", "::1", "[::1]");
    private static final String HOST_ALIAS = "host.docker.internal";
    private static final Pattern URL = Pattern.compile("//([A-Za-z0-9_.\\-\\[\\]:]+?):(\\d{2,5})(?=[/;?\\s\"',)]|$)");
    private static final Pattern PROXY_PASS = Pattern.compile("proxy_pass\\s+https?://([^/:;\\s]+)(?::(\\d+))?");
    private static final Pattern LOCATION = Pattern.compile("location\\s+[=~^*]*\\s*(\\S+)\\s*\\{");
    private static final Pattern VITE_PROXY = Pattern.compile("['\"]?(/[\\w\\-/.*^$]*)['\"]?\\s*:\\s*(?:\\{[^}]*?target\\s*:\\s*)?['\"](https?://[^'\"]+)['\"]");
    private static final Pattern CRA_PROXY = Pattern.compile("\"proxy\"\\s*:\\s*\"(https?://[^\"]+)\"");

    private AppLinks() {
    }

    /** What link discovery needs to know about one running app. */
    record Endpoint(String id, boolean container, Integer pid, String workingDir, String containerName,
                    String composeProject, String composeService, String command, boolean probeWorthy, Set<Integer> ports) {
    }

    /** A URL found somewhere: host + port, and a label for where it was found. */
    record Target(String host, int port, String via) {
    }

    static Map<String, List<AppLink>> discover(List<Endpoint> apps, DockerCli docker) {
        Map<String, Map<String, AppLink>> out = new LinkedHashMap<>();
        Resolver resolver = new Resolver(apps);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Map<Endpoint, Future<List<Target>>> found = new LinkedHashMap<>();
            for (Endpoint app : apps) {
                found.put(app, executor.submit(() -> app.container() ? containerTargets(app, docker) : localTargets(app)));
            }
            for (Map.Entry<Endpoint, Future<List<Target>>> e : found.entrySet()) {
                try {
                    for (Target t : e.getValue().get()) {
                        resolver.resolve(e.getKey(), t.host(), t.port())
                                .ifPresent(target -> add(out, e.getKey().id(), new AppLink(target, t.via(), false)));
                    }
                } catch (Exception ignored) {
                    // evidence is best effort
                }
            }
        }
        liveConnections(apps, resolver).forEach((from, targets) ->
                targets.forEach(target -> add(out, from, new AppLink(target, "open connection", true))));

        Map<String, List<AppLink>> result = new LinkedHashMap<>();
        out.forEach((k, v) -> result.put(k, List.copyOf(v.values())));
        return result;
    }

    /** One link per target; a live connection marks a configured link as live too. */
    private static void add(Map<String, Map<String, AppLink>> out, String from, AppLink link) {
        if (from.equals(link.targetId())) return;
        Map<String, AppLink> links = out.computeIfAbsent(from, k -> new LinkedHashMap<>());
        AppLink existing = links.get(link.targetId());
        if (existing == null) links.put(link.targetId(), link);
        else if (link.live() && !existing.live()) links.put(link.targetId(), new AppLink(existing.targetId(), existing.via(), true));
    }

    // ------------------------------------------------------------------ evidence

    private static List<Target> containerTargets(Endpoint app, DockerCli docker) {
        List<Target> out = new ArrayList<>();
        ProcessRunner.Captured env = docker.run(TIMEOUT, "inspect", "--format", "{{range .Config.Env}}{{println .}}{{end}}", app.containerName());
        if (env.ok()) out.addAll(envTargets(env.stdout()));
        if (app.probeWorthy()) {
            ProcessRunner.Captured nginx = docker.run(TIMEOUT, "exec", app.containerName(), "sh", "-c",
                    "cat /etc/nginx/conf.d/*.conf /etc/nginx/nginx.conf 2>/dev/null");
            if (nginx.ok() || !nginx.stdout().isBlank()) out.addAll(nginxTargets(nginx.stdout()));
        }
        return out;
    }

    private static List<Target> localTargets(Endpoint app) {
        if (app.workingDir() == null) return List.of();
        Path dir = Path.of(app.workingDir());
        List<Target> out = new ArrayList<>();
        for (String name : List.of("vite.config.ts", "vite.config.js", "vite.config.mts", "vite.config.mjs", "vite.config.cjs")) {
            read(dir.resolve(name)).ifPresent(text -> out.addAll(viteTargets(text)));
        }
        read(dir.resolve("package.json")).ifPresent(text -> {
            Matcher m = CRA_PROXY.matcher(text);
            if (m.find()) urlTarget(m.group(1), "dev-server proxy").ifPresent(out::add);
        });
        for (String name : List.of("application.properties", "application.yml", "application.yaml")) {
            read(dir.resolve("src/main/resources").resolve(name)).ifPresent(text -> out.addAll(configTargets(text, name)));
        }
        return out;
    }

    static List<Target> envTargets(String env) {
        List<Target> out = new ArrayList<>();
        for (String line : env.lines().toList()) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq);
            Matcher m = URL.matcher(line.substring(eq + 1));
            while (m.find()) out.add(new Target(m.group(1), Integer.parseInt(m.group(2)), key));
        }
        return out;
    }

    static List<Target> nginxTargets(String conf) {
        List<Target> out = new ArrayList<>();
        Matcher m = PROXY_PASS.matcher(conf);
        while (m.find()) {
            String location = null;
            Matcher loc = LOCATION.matcher(conf.substring(0, m.start()));
            while (loc.find()) location = loc.group(1);
            int port = m.group(2) == null ? 80 : Integer.parseInt(m.group(2));
            out.add(new Target(m.group(1), port, "nginx proxy" + (location == null ? "" : " " + location)));
        }
        return out;
    }

    static List<Target> viteTargets(String config) {
        List<Target> out = new ArrayList<>();
        int proxy = config.indexOf("proxy");
        if (proxy < 0) return out;
        Matcher m = VITE_PROXY.matcher(config.substring(proxy));
        while (m.find()) urlTarget(m.group(2), "Vite proxy " + m.group(1)).ifPresent(out::add);
        return out;
    }

    static List<Target> configTargets(String text, String file) {
        List<Target> out = new ArrayList<>();
        for (String line : text.lines().toList()) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#")) continue;
            Matcher m = URL.matcher(trimmed);
            String key = trimmed.split("[:=]", 2)[0].trim();
            while (m.find()) out.add(new Target(m.group(1), Integer.parseInt(m.group(2)), file + " " + key));
        }
        return out;
    }

    private static Optional<Target> urlTarget(String url, String via) {
        Matcher m = Pattern.compile("^https?://([^/:]+)(?::(\\d+))?").matcher(url);
        if (!m.find()) return Optional.empty();
        int port = m.group(2) != null ? Integer.parseInt(m.group(2)) : url.startsWith("https") ? 443 : 80;
        return Optional.of(new Target(m.group(1), port, via));
    }

    private static Optional<String> read(Path file) {
        try {
            return Files.isRegularFile(file) && Files.size(file) < 512_000 ? Optional.of(Files.readString(file)) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Local processes with an established TCP connection to another app's port on this machine. */
    private static Map<String, Set<String>> liveConnections(List<Endpoint> apps, Resolver resolver) {
        Map<Integer, Endpoint> byPid = new HashMap<>();
        long self = ProcessHandle.current().pid();
        // Mundane's own connections are the health probes of this very scan - not links
        apps.stream().filter(a -> !a.container() && a.pid() != null && a.pid() != self).forEach(a -> byPid.put(a.pid(), a));
        Map<String, Set<String>> out = new LinkedHashMap<>();
        if (byPid.isEmpty()) return out;
        ProcessRunner.Captured r = ProcessRunner.capture(List.of("lsof", "-nP", "-iTCP", "-sTCP:ESTABLISHED", "-F", "pn"), null, TIMEOUT);
        Endpoint current = null;
        for (String line : r.stdout().lines().toList()) {
            if (line.startsWith("p")) {
                current = byPid.get(Integer.parseInt(line.substring(1)));
            } else if (line.startsWith("n") && current != null && line.contains("->")) {
                String remote = line.substring(line.indexOf("->") + 2);
                int colon = remote.lastIndexOf(':');
                if (colon < 0) continue;
                String host = remote.substring(0, colon);
                int port;
                try {
                    port = Integer.parseInt(remote.substring(colon + 1));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (!LOOPBACK.contains(host)) continue;
                Endpoint from = current;
                resolver.resolve(from, host, port).ifPresent(t -> out.computeIfAbsent(from.id(), k -> new java.util.LinkedHashSet<>()).add(t));
            }
        }
        return out;
    }

    /** Turns a host + port seen from one app into the app that answers there. */
    static final class Resolver {
        private final Map<Integer, String> byHostPort = new HashMap<>();
        private final Map<String, String> byContainerName = new HashMap<>();
        private final Map<String, String> byService = new HashMap<>();

        Resolver(List<Endpoint> apps) {
            for (Endpoint a : apps) {
                a.ports().forEach(p -> byHostPort.putIfAbsent(p, a.id()));
                if (a.container()) {
                    byContainerName.put(a.containerName(), a.id());
                    if (a.composeService() != null) byService.put(a.composeProject() + "/" + a.composeService(), a.id());
                }
            }
        }

        Optional<String> resolve(Endpoint from, String host, int port) {
            String h = host.toLowerCase();
            boolean loopback = LOOPBACK.contains(h);
            if (from.container()) {
                // inside a container localhost is the container itself; the host machine is host.docker.internal
                if (h.equals(HOST_ALIAS)) return Optional.ofNullable(byHostPort.get(port));
                if (loopback) return Optional.empty();
                String sameProject = byService.get(from.composeProject() + "/" + host);
                if (sameProject != null) return Optional.of(sameProject);
                return Optional.ofNullable(byContainerName.get(host));
            }
            if (loopback || h.equals(HOST_ALIAS)) return Optional.ofNullable(byHostPort.get(port));
            return Optional.empty();
        }
    }
}
