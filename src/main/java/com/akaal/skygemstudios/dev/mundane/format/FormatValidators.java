package com.akaal.skygemstudios.dev.mundane.format;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Syntax checks per file format. Built-in checks always run; checks using external tools
 * ({@code docker build --check}, {@code docker compose config}, {@code nginx -t}) run when Docker is available.
 */
@Component
public class FormatValidators {

    private static final Set<String> DOCKERFILE_INSTRUCTIONS = Set.of("FROM", "RUN", "CMD", "LABEL", "MAINTAINER", "EXPOSE",
            "ENV", "ADD", "COPY", "ENTRYPOINT", "VOLUME", "USER", "WORKDIR", "ARG", "ONBUILD", "STOPSIGNAL", "HEALTHCHECK", "SHELL");
    private static final Pattern HEREDOC = Pattern.compile("<<-?\\s*['\"]?([A-Za-z_][A-Za-z0-9_]*)['\"]?");
    private static final Pattern LINE = Pattern.compile("line (\\d+)");
    private static final Pattern NGINX_LINE = Pattern.compile(":(\\d+)$");
    private static final String FIELD = "body.content";

    private final DockerCli docker;
    private final YAMLMapper yaml = YAMLMapper.builder().build();
    private final JsonMapper json = JsonMapper.builder().build();

    public FormatValidators(DockerCli docker) {
        this.docker = docker;
    }

    public List<ValidatorInfo> describe() {
        boolean dockerUp = docker.available();
        return List.of(
                new ValidatorInfo(FileFormat.DOCKERFILE, "Instruction check, then docker build --check (BuildKit lint)", "docker", dockerUp),
                new ValidatorInfo(FileFormat.COMPOSE, "YAML parse, then docker compose config", "docker compose", dockerUp),
                new ValidatorInfo(FileFormat.YAML, "YAML parse", null, true),
                new ValidatorInfo(FileFormat.JSON, "JSON parse", null, true),
                new ValidatorInfo(FileFormat.NGINX, "Brace balance, then nginx -t in nginx:alpine (when the image is present)", "docker", dockerUp),
                new ValidatorInfo(FileFormat.PROPERTIES, "No check", null, true),
                new ValidatorInfo(FileFormat.IGNORE, "No check", null, true),
                new ValidatorInfo(FileFormat.TEXT, "No check", null, true));
    }

    /**
     * @param target where the file will be written; its folder is used as build context / compose project dir
     */
    public List<ValidationIssue> validate(FileFormat format, String content, Path target) {
        return switch (format) {
            case DOCKERFILE -> dockerfile(content, target);
            case COMPOSE -> compose(content, target);
            case YAML -> yaml(content);
            case JSON -> json(content);
            case NGINX -> nginx(content);
            case PROPERTIES, IGNORE, TEXT -> List.of();
        };
    }

    // ------------------------------------------------------------------ dockerfile

    private List<ValidationIssue> dockerfile(String content, Path target) {
        List<ValidationIssue> issues = new ArrayList<>();
        String[] lines = content.split("\n", -1);
        boolean continuation = false;
        String heredocEnd = null;
        boolean seenFrom = false;
        boolean first = true;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (heredocEnd != null) {
                if (line.equals(heredocEnd)) heredocEnd = null;
                continue;
            }
            boolean wasContinuation = continuation;
            continuation = line.endsWith("\\");
            if (wasContinuation || line.isEmpty() || line.startsWith("#")) continue;
            Matcher heredoc = HEREDOC.matcher(line);
            if (heredoc.find()) heredocEnd = heredoc.group(1);
            String instruction = line.split("\\s+")[0].toUpperCase();
            if (!DOCKERFILE_INSTRUCTIONS.contains(instruction)) {
                issues.add(error(i + 1, "Unknown instruction '" + line.split("\\s+")[0] + "'", "Valid instructions: " + DOCKERFILE_INSTRUCTIONS));
                continue;
            }
            if (first && !instruction.equals("FROM") && !instruction.equals("ARG")) {
                issues.add(error(i + 1, "A Dockerfile must start with FROM (or ARG before FROM)", null));
            }
            first = false;
            seenFrom |= instruction.equals("FROM");
            if ((instruction.equals("COPY") || instruction.equals("ADD")) && !line.contains("--from")) {
                String[] parts = line.trim().split("\\s+");
                java.util.List<String> args = java.util.Arrays.stream(parts).skip(1).filter(a -> !a.startsWith("--")).toList();
                for (String source : args.subList(0, Math.max(0, args.size() - 1))) {
                    if (source.startsWith("/") && !source.startsWith("[")) {
                        issues.add(error(i + 1, instruction + " source '" + source + "' is an absolute path - Docker can only copy files from inside the build context",
                                "Use a path relative to the project folder, e.g. target/app.jar"));
                    }
                }
            }
        }
        if (!seenFrom) issues.add(error(null, "No FROM instruction", "Start with e.g. FROM eclipse-temurin:21-jre"));
        if (!issues.isEmpty() || !docker.available()) {
            if (issues.isEmpty()) issues.add(info("Docker is not running - only the built-in Dockerfile check ran"));
            return issues;
        }

        Path dir = target != null && target.getParent() != null && Files.isDirectory(target.getParent()) ? target.getParent() : null;
        return withTempFile(content, "Dockerfile", file -> {
            Path context = dir != null ? dir : file.getParent();
            ProcessRunner.Captured r = docker.run(Duration.ofSeconds(60), context,
                    List.of("build", "--check", "-f", file.toString(), context.toString()));
            List<ValidationIssue> found = new ArrayList<>();
            if (r.timedOut()) {
                found.add(warning(null, "docker build --check timed out", null));
                return found;
            }
            String[] out = r.output().split("\n");
            for (int i = 0; i < out.length; i++) {
                String l = out[i].trim();
                if (l.startsWith("WARNING:")) {
                    String detail = i + 1 < out.length ? out[i + 1].trim() : "";
                    Matcher m = LINE.matcher(detail);
                    found.add(warning(m.find() ? Integer.valueOf(m.group(1)) : null,
                            l.substring(8).trim().replaceAll(" - https?://\\S+", "") + (detail.isEmpty() ? "" : ": " + detail), null));
                } else if (l.startsWith("ERROR:") && l.contains("dockerfile parse error")) {
                    Matcher m = LINE.matcher(l);
                    found.add(error(m.find() ? Integer.valueOf(m.group(1)) : null, l.replaceFirst(".*dockerfile parse error[^:]*:\\s*", ""), null));
                } else if (l.startsWith("ERROR:")) {
                    found.add(warning(null, "docker build --check could not finish: " + l.substring(6).trim(), "Usually a network or registry problem resolving the base image"));
                }
            }
            return found;
        });
    }

    // ------------------------------------------------------------------ compose / yaml / json

    private List<ValidationIssue> compose(String content, Path target) {
        List<ValidationIssue> issues = yaml(content);
        if (!issues.isEmpty() || !docker.available()) {
            if (issues.isEmpty()) issues = List.of(info("Docker is not running - only the YAML syntax was checked"));
            return issues;
        }
        Path projectDir = target != null && target.getParent() != null && Files.isDirectory(target.getParent()) ? target.getParent() : null;
        return withTempFile(content, "compose.yaml", file -> {
            List<String> args = new ArrayList<>(List.of("compose", "--project-directory",
                    (projectDir != null ? projectDir : file.getParent()).toString(), "-f", file.toString(), "config", "-q"));
            ProcessRunner.Captured r = docker.run(Duration.ofSeconds(30), file.getParent(), args);
            if (r.ok()) return List.of();
            List<ValidationIssue> found = new ArrayList<>();
            for (String l : r.output().split("\n")) {
                if (!l.isBlank()) found.add(error(null, l.replace(file.toString(), "compose file").trim(), null));
            }
            return found;
        });
    }

    private List<ValidationIssue> yaml(String content) {
        try {
            yaml.readTree(content);
            return List.of();
        } catch (JacksonException e) {
            return List.of(error(e.getLocation() != null ? e.getLocation().getLineNr() : null, "Invalid YAML: " + e.getOriginalMessage(), null));
        }
    }

    private List<ValidationIssue> json(String content) {
        try {
            json.readTree(content);
            return List.of();
        } catch (JacksonException e) {
            return List.of(error(e.getLocation() != null ? e.getLocation().getLineNr() : null, "Invalid JSON: " + e.getOriginalMessage(), null));
        }
    }

    // ------------------------------------------------------------------ nginx

    private List<ValidationIssue> nginx(String content) {
        List<ValidationIssue> issues = new ArrayList<>();
        int depth = 0;
        String[] lines = content.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].replaceAll("#.*$", "");
            for (char c : line.toCharArray()) {
                if (c == '{') depth++;
                if (c == '}') depth--;
                if (depth < 0) {
                    issues.add(error(i + 1, "Unexpected '}'", null));
                    depth = 0;
                }
            }
        }
        if (depth > 0) issues.add(error(lines.length, depth + " unclosed '{'", null));
        if (!issues.isEmpty() || !docker.available() || !docker.imageExists("nginx:alpine")) {
            if (issues.isEmpty()) issues.add(info("Pull nginx:alpine (docker pull nginx:alpine) to enable the full nginx -t check"));
            return issues;
        }
        return withTempFile(content, "default.conf", file -> {
            ProcessRunner.Captured r = docker.run(Duration.ofSeconds(30), "run", "--rm", "-v",
                    file + ":/etc/nginx/conf.d/default.conf:ro", "nginx:alpine", "nginx", "-t");
            if (r.ok()) return List.of();
            List<ValidationIssue> found = new ArrayList<>();
            for (String l : r.output().split("\n")) {
                if (!l.contains("[emerg]")) continue;
                String message = l.replaceFirst(".*\\[emerg]\\s*\\d+#\\d+:\\s*", "").replace("/etc/nginx/conf.d/default.conf", "config");
                Matcher m = NGINX_LINE.matcher(message.replaceAll(" in config:", ":"));
                Integer lineNo = m.find() ? Integer.valueOf(m.group(1)) : null;
                boolean upstream = message.contains("host not found");
                found.add(new ValidationIssue(upstream ? Severity.WARNING : Severity.ERROR, FIELD, lineNo, "nginx: " + message,
                        upstream ? "Upstream hosts (e.g. backend) only resolve inside the compose network - fine if that is where it runs" : null));
            }
            return found;
        });
    }

    // ------------------------------------------------------------------ helpers

    private interface FileCheck {
        List<ValidationIssue> check(Path file);
    }

    private List<ValidationIssue> withTempFile(String content, String fileName, FileCheck check) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("mundane-check-");
            Path file = dir.resolve(fileName);
            Files.writeString(file, content);
            return check.check(file);
        } catch (IOException e) {
            return List.of(warning(null, "Could not run the format check: " + e.getMessage(), null));
        } finally {
            if (dir != null) {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                } catch (IOException ignored) {
                    // temp files
                }
            }
        }
    }

    private static ValidationIssue error(Integer line, String message, String hint) {
        return new ValidationIssue(Severity.ERROR, FIELD, line, message, hint);
    }

    private static ValidationIssue warning(Integer line, String message, String hint) {
        return new ValidationIssue(Severity.WARNING, FIELD, line, message, hint);
    }

    private static ValidationIssue info(String message) {
        return new ValidationIssue(Severity.INFO, FIELD, null, message, null);
    }
}
