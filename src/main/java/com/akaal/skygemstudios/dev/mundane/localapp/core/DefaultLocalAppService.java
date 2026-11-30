package com.akaal.skygemstudios.dev.mundane.localapp.core;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.localapp.LocalAppService;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.AppKind;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.AppLink;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.AppSource;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.LocalApp;
import com.akaal.skygemstudios.dev.mundane.project.core.ProjectRepository;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds applications listening on TCP ports and recognises Spring Boot and React ones:
 * <ol>
 *   <li>{@code lsof} lists listening sockets and their processes; {@code ps} gives command lines and uptimes.</li>
 *   <li>Java processes: Spring Boot jars on the classpath, or a {@code -jar} whose manifest has {@code Spring-Boot-Version}.</li>
 *   <li>Node processes: {@code package.json} in the working directory (react, vite, next, react-scripts).</li>
 *   <li>Docker containers publishing ports are taken from {@code docker ps}.</li>
 *   <li>A quick HTTP check confirms / detects the rest: {@code /actuator/health}, Spring's JSON error body, React markers in the page.</li>
 * </ol>
 */
@Slf4j
@Service
public class DefaultLocalAppService implements LocalAppService {

    private static final Duration CMD_TIMEOUT = Duration.ofSeconds(10);
    private static final Pattern SPRING_BOOT_JAR = Pattern.compile("spring-boot-(\\d+\\.\\d+\\.\\d+[A-Za-z0-9.-]*?)\\.jar");
    private static final Pattern MAIN_CLASS = Pattern.compile("^([a-z_][\\w]*\\.)+[A-Z][\\w$]*$");
    private static final Pattern APP_NAME_ARG = Pattern.compile("--spring\\.application\\.name=(\\S+)");
    private static final Pattern HOST_PORT = Pattern.compile(":(\\d+)->");
    private static final Pattern TITLE = Pattern.compile("<title>([^<]{1,120})</title>", Pattern.CASE_INSENSITIVE);
    private static final Set<String> DOCKER_FORWARDERS = Set.of("com.docke", "com.docker", "vpnkit", "docker-pr", "docker-proxy", "Docker");
    private static final Pattern INFRA_IMAGE = Pattern.compile("(?i)(mysql|mariadb|postgres|mongo|redis|rabbitmq|kafka|zookeeper|elasticsearch|opensearch|memcached|minio|localstack)");

    private final DockerCli docker;
    private final ProjectRepository projects;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(800)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final Map<String, JarInfo> jarCache = new ConcurrentHashMap<>();

    public DefaultLocalAppService(DockerCli docker, ProjectRepository projects) {
        this.docker = docker;
        this.projects = projects;
    }

    // ------------------------------------------------------------------ scan

    @Override
    public Flux<LocalApp> scan(boolean all) {
        return Mono.fromCallable(() -> scanNow(all)).subscribeOn(Schedulers.boundedElastic()).flatMapMany(Flux::fromIterable);
    }

    private record Listener(int pid, String shortCommand, Map<Integer, String> ports) {
    }

    private record Proc(int pid, int ppid, String etime, String command) {
    }

    private record Probe(AppKind kind, String health, String hint) {
    }

    private record JarInfo(long modified, String springBootVersion, String title, String startClass) {
    }

    List<LocalApp> scanNow(boolean all) throws Exception {
        Map<Integer, Listener> listeners = listeners();
        Map<Integer, Proc> procs = processes(listeners.keySet());
        Map<Integer, String> cwds = workingDirs(listeners.keySet());
        long self = ProcessHandle.current().pid();
        Set<Long> selfAndAncestors = selfAndAncestors();

        List<Candidate> candidates = new ArrayList<>();
        for (Listener l : listeners.values()) {
            if (DOCKER_FORWARDERS.stream().anyMatch(f -> l.shortCommand().startsWith(f))) continue; // shown as containers
            Proc p = procs.get(l.pid());
            String command = p == null ? l.shortCommand() : p.command();
            candidates.add(classifyProcess(l, p, command, cwds.get(l.pid()), l.pid() == self));
        }
        candidates.addAll(containers());

        // confirm / detect over HTTP (in parallel, short timeouts)
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Map<Candidate, Future<Probe>> probes = new LinkedHashMap<>();
            for (Candidate c : candidates) {
                if (c.shouldProbe()) probes.put(c, executor.submit(() -> probe(c)));
            }
            for (Map.Entry<Candidate, Future<Probe>> e : probes.entrySet()) {
                try {
                    e.getKey().apply(e.getValue().get());
                } catch (Exception ignored) {
                    // probe failures just leave the process-based classification
                }
            }
        }

        Map<String, List<AppLink>> links = AppLinks.discover(candidates.stream().map(Candidate::endpoint).toList(), docker);

        List<ProjectDefinition> allProjects = projects.all();
        List<LocalApp> apps = new ArrayList<>();
        for (Candidate c : candidates) {
            if (!all && c.kind != AppKind.SPRING_BOOT && c.kind != AppKind.REACT) continue;
            Optional<ProjectDefinition> project = projectFor(c.workingDir, allProjects);
            boolean stoppable = !c.self && (c.source == AppSource.DOCKER
                    || (c.kind != AppKind.OTHER && (c.pid == null || !selfAndAncestors.contains(c.pid.longValue()))));
            int firstPort = c.ports.isEmpty() ? 0 : c.ports.firstKey();
            apps.add(new LocalApp(c.id(), c.kind, c.source, c.name, c.framework, List.copyOf(c.ports.keySet()),
                    firstPort == 0 ? null : "http://localhost:" + firstPort, c.health, c.pid, c.uptime, c.workingDir,
                    shorten(c.command), c.containerName, c.image,
                    project.map(ProjectDefinition::id).orElse(null), project.map(ProjectDefinition::name).orElse(null), c.self, stoppable,
                    links.getOrDefault(c.id(), List.of())));
        }
        apps.sort(Comparator.comparing((LocalApp a) -> a.kind().ordinal()).thenComparing(a -> a.ports().isEmpty() ? 0 : a.ports().getFirst()));
        return apps;
    }

    /** Mutable classification state of one app. */
    private static final class Candidate {
        AppSource source;
        AppKind kind = AppKind.OTHER;
        String name;
        String framework;
        String health;
        Integer pid;
        String uptime;
        String workingDir;
        String command;
        String containerName;
        String image;
        String composeProject;
        String composeService;
        boolean self;
        boolean probeWorthy;
        final java.util.TreeMap<Integer, String> ports = new java.util.TreeMap<>();

        String id() {
            return source == AppSource.DOCKER ? "container-" + containerName : "pid-" + pid;
        }

        AppLinks.Endpoint endpoint() {
            return new AppLinks.Endpoint(id(), source == AppSource.DOCKER, pid, workingDir, containerName, composeProject, composeService,
                    command, probeWorthy, java.util.Set.copyOf(ports.keySet()));
        }

        boolean shouldProbe() {
            return probeWorthy && !ports.isEmpty();
        }

        void apply(Probe probe) {
            if (probe == null) return;
            if (probe.health() != null) health = probe.health();
            if ((kind == AppKind.JAVA || kind == AppKind.OTHER || kind == AppKind.NODE) && probe.kind() != null) {
                if (!(kind == AppKind.NODE && probe.kind() == AppKind.SPRING_BOOT)) kind = probe.kind();
                if (framework == null && probe.hint() != null) framework = probe.hint();
            }
        }
    }

    private Candidate classifyProcess(Listener l, Proc p, String command, String cwd, boolean self) {
        Candidate c = new Candidate();
        c.source = AppSource.PROCESS;
        c.pid = l.pid();
        c.ports.putAll(l.ports());
        c.command = command;
        c.workingDir = cwd;
        c.self = self;
        c.uptime = p == null ? null : humanUptime(p.etime());
        c.name = cwd != null ? Path.of(cwd).getFileName() == null ? cwd : Path.of(cwd).getFileName().toString() : l.shortCommand();
        String exe = command.split("\\s+")[0];
        String exeName = exe.substring(exe.lastIndexOf('/') + 1);

        if (exeName.equals("java") || l.shortCommand().equals("java")) {
            c.kind = AppKind.JAVA;
            c.probeWorthy = true;
            Matcher boot = SPRING_BOOT_JAR.matcher(command);
            String version = boot.find() ? boot.group(1) : null;
            String jar = jarArgument(command);
            if (jar != null) {
                JarInfo info = jarInfo(cwd == null ? Path.of(jar) : Path.of(cwd).resolve(jar));
                if (info != null && info.springBootVersion() != null) version = info.springBootVersion();
                if (info != null && info.title() != null) c.name = info.title();
                else c.name = Path.of(jar).getFileName().toString().replaceFirst("(-\\d[\\w.]*)?\\.jar$", "");
            } else {
                mainClass(command).ifPresent(m -> c.name = m.substring(m.lastIndexOf('.') + 1));
            }
            Matcher appName = APP_NAME_ARG.matcher(command);
            if (appName.find()) c.name = appName.group(1);
            if (version != null || command.contains("org.springframework.boot")) {
                c.kind = AppKind.SPRING_BOOT;
                c.framework = "Spring Boot" + (version == null ? "" : " " + version);
            }
        } else if (exeName.equals("node") || l.shortCommand().equals("node") || exeName.equals("bun") || exeName.equals("deno")) {
            c.kind = AppKind.NODE;
            c.probeWorthy = true;
            readPackageJson(cwd).ifPresent(pkg -> {
                Map<String, String> deps = dependencies(pkg);
                if (pkg.hasNonNull("name")) c.name = pkg.get("name").asString(c.name);
                if (deps.containsKey("react")) {
                    c.kind = AppKind.REACT;
                    String tool = deps.containsKey("next") ? "Next.js" : deps.containsKey("vite") ? "Vite"
                            : deps.containsKey("react-scripts") ? "Create React App" : deps.containsKey("@remix-run/react") ? "Remix" : null;
                    c.framework = "React " + deps.get("react").replaceAll("[^0-9.]", "") + (tool == null ? "" : " · " + tool);
                }
            });
        }
        return c;
    }

    private List<Candidate> containers() {
        if (!docker.available()) return List.of();
        ProcessRunner.Captured r = docker.run(CMD_TIMEOUT, "ps", "--format", "{{json .}}");
        if (!r.ok()) return List.of();
        List<Candidate> out = new ArrayList<>();
        r.stdout().lines().filter(l -> l.startsWith("{")).map(json::readTree).forEach(n -> {
            Candidate c = new Candidate();
            c.source = AppSource.DOCKER;
            c.containerName = n.path("Names").asString("");
            c.name = c.containerName;
            c.image = n.path("Image").asString("");
            c.command = n.path("Command").asString("").replace("\"", "");
            c.uptime = n.path("RunningFor").asString("").replace(" ago", "");
            Matcher m = HOST_PORT.matcher(n.path("Ports").asString(""));
            while (m.find()) c.ports.put(Integer.parseInt(m.group(1)), "127.0.0.1");
            if (c.ports.isEmpty()) return;
            String labels = n.path("Labels").asString("");
            if (labels.contains("com.docker.compose.service=")) {
                Matcher svc = Pattern.compile("com\\.docker\\.compose\\.service=([^,]+)").matcher(labels);
                if (svc.find()) {
                    c.composeService = svc.group(1);
                    c.name = svc.group(1) + " (" + c.containerName + ")";
                }
                Matcher project = Pattern.compile("com\\.docker\\.compose\\.project=([^,]+)").matcher(labels);
                if (project.find()) c.composeProject = project.group(1);
            }
            boolean infra = INFRA_IMAGE.matcher(c.image).find();
            c.probeWorthy = !infra;
            if (c.command.contains("java")) c.kind = AppKind.JAVA;
            else if (c.command.contains("node") || c.command.contains("npm")) c.kind = AppKind.NODE;
            out.add(c);
        });
        return out;
    }

    // ------------------------------------------------------------------ HTTP fingerprint

    private record Response(int status, java.net.http.HttpHeaders headers, String body) {
    }

    private Probe probe(Candidate c) {
        for (Map.Entry<Integer, String> port : c.ports.entrySet().stream().limit(3).toList()) {
            String base = "http://" + port.getValue() + ":" + port.getKey();
            Optional<Response> actuator = get(base + "/actuator/health");
            if (actuator.isPresent()) {
                Response r = actuator.get();
                String health = healthStatus(r.body());
                if (health != null) return new Probe(AppKind.SPRING_BOOT, health, "Spring Boot");
                if (springSignature(r)) return new Probe(AppKind.SPRING_BOOT, null, "Spring Boot");
            }
            Optional<Response> rootResponse = get(base + "/");
            if (rootResponse.isEmpty()) continue;
            Response root = rootResponse.get();
            if (springSignature(root)) return new Probe(AppKind.SPRING_BOOT, null, "Spring Boot");
            String body = root.body();
            if (body.contains("__NEXT_DATA__") || body.contains("/_next/static")) return new Probe(AppKind.REACT, null, "React · Next.js");
            boolean vite = body.contains("/@vite/client");
            boolean react = body.contains("@react-refresh") || body.contains("id=\"root\"") || body.contains("react-dom") || body.contains("static/js/main.");
            if (react) return new Probe(AppKind.REACT, null, vite ? "React · Vite" : "React");
            if (c.source == AppSource.DOCKER) {
                Matcher title = TITLE.matcher(body);
                if (title.find() && c.framework == null) c.framework = title.group(1).trim();
            }
        }
        return null;
    }

    /** Actuator status ("UP", "DOWN"...) - only when it is a real health document. */
    private String healthStatus(String body) {
        try {
            JsonNode status = json.readTree(body).path("status");
            return status.isString() ? status.asString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Responses only Spring produces: its JSON error body (timestamp/path/status/error), the Whitelabel page,
     * Spring 6+'s "No static resource" message, or the three Vary headers of Spring's CORS processing.
     */
    private static boolean springSignature(Response r) {
        String body = r.body();
        String trimmed = body.stripLeading();
        if (trimmed.startsWith("{") && body.contains("\"timestamp\"") && body.contains("\"path\"") && body.contains("\"status\"") && body.contains("\"error\"")) {
            return true;
        }
        if (body.contains("Whitelabel Error Page") || body.contains("No static resource")) return true;
        List<String> vary = r.headers().allValues("Vary").stream().flatMap(v -> java.util.Arrays.stream(v.split(","))).map(String::trim).toList();
        return vary.contains("Origin") && vary.contains("Access-Control-Request-Method") && vary.contains("Access-Control-Request-Headers");
    }

    /** GET with a short timeout; first 64 KB of the body, empty on any failure. */
    private Optional<Response> get(String url) {
        try {
            HttpResponse<InputStream> response = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMillis(1500))
                    .header("Accept", "text/html,application/json").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                return Optional.of(new Response(response.statusCode(), response.headers(), new String(in.readNBytes(65536), StandardCharsets.UTF_8)));
            }
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ system queries

    /** pid -> ports (with the address to reach them). */
    private Map<Integer, Listener> listeners() {
        ProcessRunner.Captured r = ProcessRunner.capture(List.of("lsof", "-nP", "-iTCP", "-sTCP:LISTEN", "-F", "pcn"), null, CMD_TIMEOUT);
        Map<Integer, Listener> out = new LinkedHashMap<>();
        int pid = -1;
        String cmd = "";
        for (String line : r.stdout().split("\n")) {
            if (line.isEmpty()) continue;
            char f = line.charAt(0);
            String v = line.substring(1);
            switch (f) {
                case 'p' -> pid = Integer.parseInt(v);
                case 'c' -> cmd = v;
                case 'n' -> {
                    int colon = v.lastIndexOf(':');
                    if (colon < 0 || pid < 0) break;
                    String host = v.substring(0, colon).replace("[", "").replace("]", "");
                    int port;
                    try {
                        port = Integer.parseInt(v.substring(colon + 1));
                    } catch (NumberFormatException e) {
                        break;
                    }
                    String reach = host.equals("*") || host.equals("0.0.0.0") ? "127.0.0.1" : host.contains(":") ? "[" + host + "]" : host;
                    String c = cmd;
                    out.computeIfAbsent(pid, k -> new Listener(k, c, new LinkedHashMap<>())).ports().putIfAbsent(port, reach);
                }
                default -> {
                }
            }
        }
        return out;
    }

    private Map<Integer, Proc> processes(Set<Integer> pids) {
        Map<Integer, Proc> out = new LinkedHashMap<>();
        if (pids.isEmpty()) return out;
        ProcessRunner.Captured r = ProcessRunner.capture(List.of("ps", "-o", "pid=,ppid=,etime=,command=", "-p", join(pids)), null, CMD_TIMEOUT);
        for (String line : r.stdout().split("\n")) {
            String[] parts = line.trim().split("\\s+", 4);
            if (parts.length < 4) continue;
            try {
                out.put(Integer.parseInt(parts[0]), new Proc(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), parts[2], parts[3]));
            } catch (NumberFormatException ignored) {
                // header or garbage
            }
        }
        return out;
    }

    private Map<Integer, String> workingDirs(Set<Integer> pids) {
        Map<Integer, String> out = new LinkedHashMap<>();
        if (pids.isEmpty()) return out;
        ProcessRunner.Captured r = ProcessRunner.capture(List.of("lsof", "-a", "-d", "cwd", "-F", "pn", "-p", join(pids)), null, CMD_TIMEOUT);
        int pid = -1;
        for (String line : r.stdout().split("\n")) {
            if (line.startsWith("p")) pid = Integer.parseInt(line.substring(1));
            else if (line.startsWith("n") && pid > 0) out.put(pid, line.substring(1));
        }
        return out;
    }

    private static Set<Long> selfAndAncestors() {
        Set<Long> pids = new HashSet<>();
        Optional<ProcessHandle> p = Optional.of(ProcessHandle.current());
        while (p.isPresent()) {
            pids.add(p.get().pid());
            p = p.get().parent();
        }
        return pids;
    }

    // ------------------------------------------------------------------ helpers

    private static String jarArgument(String command) {
        String[] tokens = command.split("\\s+");
        for (int i = 0; i < tokens.length - 1; i++) {
            if (tokens[i].equals("-jar")) return tokens[i + 1];
        }
        return null;
    }

    private static Optional<String> mainClass(String command) {
        String[] tokens = command.split("\\s+");
        for (int i = 1; i < tokens.length; i++) {
            if (tokens[i].equals("-cp") || tokens[i].equals("-classpath") || tokens[i].equals("--class-path")) {
                i++;
                continue;
            }
            if (tokens[i].startsWith("-")) continue;
            if (MAIN_CLASS.matcher(tokens[i]).matches()) return Optional.of(tokens[i]);
        }
        return Optional.empty();
    }

    private JarInfo jarInfo(Path jar) {
        try {
            if (!Files.isRegularFile(jar)) return null;
            long modified = Files.getLastModifiedTime(jar).toMillis();
            JarInfo cached = jarCache.get(jar.toString());
            if (cached != null && cached.modified() == modified) return cached;
            try (JarFile file = new JarFile(jar.toFile())) {
                Manifest m = file.getManifest();
                JarInfo info = m == null ? new JarInfo(modified, null, null, null) : new JarInfo(modified,
                        m.getMainAttributes().getValue("Spring-Boot-Version"),
                        m.getMainAttributes().getValue("Implementation-Title"),
                        m.getMainAttributes().getValue("Start-Class"));
                jarCache.put(jar.toString(), info);
                return info;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private Optional<JsonNode> readPackageJson(String dir) {
        if (dir == null) return Optional.empty();
        Path file = Path.of(dir, "package.json");
        try {
            return Files.isRegularFile(file) ? Optional.of(json.readTree(Files.readString(file))) : Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static Map<String, String> dependencies(JsonNode pkg) {
        Map<String, String> deps = new LinkedHashMap<>();
        for (String section : List.of("dependencies", "devDependencies")) {
            pkg.path(section).properties().forEach(e -> deps.put(e.getKey(), e.getValue().asString("")));
        }
        return deps;
    }

    /** Longest project folder that contains the working directory. */
    private static Optional<ProjectDefinition> projectFor(String workingDir, List<ProjectDefinition> projects) {
        if (workingDir == null) return Optional.empty();
        Path wd = Path.of(workingDir).normalize();
        return projects.stream()
                .filter(p -> p.variables() != null && p.variables().get("projectDir") != null)
                .filter(p -> wd.startsWith(Path.of(p.variables().get("projectDir")).normalize()))
                .max(Comparator.comparingInt(p -> p.variables().get("projectDir").length()));
    }

    /** ps etime "[[dd-]hh:]mm:ss" -> "2d 3h", "1h 5m", "4m", "30s". */
    static String humanUptime(String etime) {
        try {
            int days = 0;
            String rest = etime;
            if (rest.contains("-")) {
                days = Integer.parseInt(rest.substring(0, rest.indexOf('-')));
                rest = rest.substring(rest.indexOf('-') + 1);
            }
            String[] parts = rest.split(":");
            int h = parts.length == 3 ? Integer.parseInt(parts[0]) : 0;
            int m = Integer.parseInt(parts[parts.length - 2]);
            int s = Integer.parseInt(parts[parts.length - 1]);
            if (days > 0) return days + "d " + h + "h";
            if (h > 0) return h + "h " + m + "m";
            if (m > 0) return m + "m";
            return s + "s";
        } catch (RuntimeException e) {
            return etime;
        }
    }

    private static String shorten(String command) {
        if (command == null) return null;
        String noClasspath = command.replaceAll("(-cp|-classpath|--class-path)\\s+\\S+", "$1 …");
        return noClasspath.length() > 240 ? noClasspath.substring(0, 240) + " …" : noClasspath;
    }

    private static String join(Set<Integer> pids) {
        return String.join(",", pids.stream().map(String::valueOf).toList());
    }

    // ------------------------------------------------------------------ stop

    @Override
    public Mono<Void> stop(String id) {
        return Mono.fromCallable(() -> {
            if (id.startsWith("container-")) {
                String name = id.substring("container-".length());
                docker.requireAvailable();
                ProcessRunner.Captured r = docker.run(Duration.ofSeconds(60), "stop", name);
                if (!r.ok()) {
                    if (r.output().contains("No such container")) throw new ResourceNotFoundException("Container", name);
                    throw new ResourceConflictException("Could not stop " + name + ": " + r.output());
                }
                return true;
            }
            long pid = Long.parseLong(id.substring("pid-".length()));
            Set<Long> protectedPids = selfAndAncestors();
            if (protectedPids.contains(pid)) throw new ResourceConflictException("That is Mundane itself - it cannot stop itself");
            ProcessHandle target = ProcessHandle.of(pid).orElseThrow(() -> new ResourceNotFoundException("Process", String.valueOf(pid)));
            Map<Integer, Proc> info = processes(Set.of((int) pid));
            String command = Optional.ofNullable(info.get((int) pid)).map(Proc::command).orElse("");
            String exe = command.split("\\s+")[0];
            String exeName = exe.substring(exe.lastIndexOf('/') + 1);
            if (!Set.of("java", "node", "bun", "deno").contains(exeName)) {
                throw new ResourceConflictException("Only Java and Node applications can be stopped from here");
            }
            List<ProcessHandle> toStop = new ArrayList<>(List.of(target));
            target.parent().ifPresent(parent -> {
                String parentCmd = Optional.ofNullable(processes(Set.of((int) parent.pid())).get((int) parent.pid())).map(Proc::command).orElse("");
                boolean launcher = parentCmd.contains("plexus-classworlds") || parentCmd.contains("org.codehaus.plexus")
                        || parentCmd.matches(".*\\bnpm( |-cli).*") || parentCmd.contains("npm-cli.js") || parentCmd.contains("gradle");
                if (launcher && !protectedPids.contains(parent.pid())) toStop.add(parent);
            });
            toStop.forEach(ProcessHandle::destroy);
            long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (System.nanoTime() < deadline && toStop.stream().anyMatch(ProcessHandle::isAlive)) {
                Thread.sleep(200);
            }
            toStop.stream().filter(ProcessHandle::isAlive).forEach(ProcessHandle::destroyForcibly);
            Thread.sleep(500);
            if (target.isAlive()) throw new ResourceConflictException("Process " + pid + " did not stop");
            log.info("Stopped local app pid {} ({})", pid, exeName);
            return true;
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }
}
