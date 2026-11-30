package com.akaal.skygemstudios.dev.mundane.detect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the port a Spring Boot app listens on: {@code server.port} in application.properties / application.yml / application.yaml
 * (src/main/resources, then config/ and the project root), falling back to Spring's default 8080.
 */
public final class SpringPorts {

    public static final int SPRING_DEFAULT = 8080;
    private static final List<String> FOLDERS = List.of("src/main/resources", "config", "");
    private static final List<String> FILES = List.of("application.properties", "application.yml", "application.yaml");
    private static final Pattern PROPERTY = Pattern.compile("(?m)^\\s*server\\.port\\s*[=:]\\s*(\\S+)");
    private static final Pattern YAML_FLAT = Pattern.compile("(?m)^server\\.port\\s*:\\s*(\\S+)");

    private SpringPorts() {
    }

    /** @param source where the port came from, e.g. "src/main/resources/application.yaml" */
    public record Detection(int port, String source) {
    }

    public static Optional<Detection> detect(Path projectDir) {
        if (projectDir == null || !Files.isDirectory(projectDir)) return Optional.empty();
        boolean springProject = Files.isRegularFile(projectDir.resolve("pom.xml")) || Files.isRegularFile(projectDir.resolve("build.gradle"))
                || Files.isRegularFile(projectDir.resolve("build.gradle.kts"));
        for (String folder : FOLDERS) {
            for (String name : FILES) {
                Path file = folder.isEmpty() ? projectDir.resolve(name) : projectDir.resolve(folder).resolve(name);
                if (!Files.isRegularFile(file)) continue;
                try {
                    String text = Files.readString(file);
                    Optional<Integer> port = name.endsWith(".properties") ? fromProperties(text) : fromYaml(text);
                    if (port.isPresent()) return Optional.of(new Detection(port.get(), projectDir.relativize(file).toString()));
                } catch (IOException ignored) {
                    // unreadable config
                }
            }
        }
        return springProject ? Optional.of(new Detection(SPRING_DEFAULT, "Spring Boot's default (no server.port set)")) : Optional.empty();
    }

    static Optional<Integer> fromProperties(String text) {
        Matcher m = PROPERTY.matcher(text);
        return m.find() ? parse(m.group(1)) : Optional.empty();
    }

    /** server: / port: nested under it (first document), or a flat "server.port:" key. */
    static Optional<Integer> fromYaml(String text) {
        Matcher flat = YAML_FLAT.matcher(text);
        if (flat.find()) return parse(flat.group(1));
        String[] lines = text.split("\\R");
        boolean inServer = false;
        for (String raw : lines) {
            if (raw.trim().equals("---")) break;
            String line = raw.replaceAll("\\s+#.*$", "");
            if (line.isBlank() || line.trim().startsWith("#")) continue;
            int indent = line.length() - line.stripLeading().length();
            String trimmed = line.trim();
            if (indent == 0) {
                // only the top-level server: block (not management.server.port)
                inServer = trimmed.equals("server:");
            } else if (inServer && trimmed.startsWith("port:")) {
                return parse(trimmed.substring("port:".length()).trim());
            }
        }
        return Optional.empty();
    }

    /** "7070", "'7070'", "${PORT:9090}" (uses the fallback), "${PORT}" (unknown). */
    static Optional<Integer> parse(String raw) {
        String v = raw.trim().replaceAll("^[\"']|[\"']$", "");
        Matcher placeholder = Pattern.compile("^\\$\\{[^:}]+:(\\d+)}$").matcher(v);
        if (placeholder.matches()) v = placeholder.group(1);
        try {
            int port = Integer.parseInt(v);
            return port > 0 && port < 65536 ? Optional.of(port) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
