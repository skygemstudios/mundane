package com.akaal.skygemstudios.dev.mundane.detect;

import com.akaal.skygemstudios.dev.mundane.common.validation.Slugs;
import com.akaal.skygemstudios.dev.mundane.detect.dto.DetectedValue;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Values Mundane can work out by itself from a project's other values. A project value always wins over a detected one.
 * <ul>
 *   <li>{@code javaVersion}: from pom.xml / Gradle / a built jar in {@code backendDir} (or {@code projectDir}),
 *       rounded up to a runtime image Mundane offers (17, 21, 25).</li>
 *   <li>{@code containerPort}: server.port from the backend's application.properties / .yml, else Spring's default 8080.</li>
 *   <li>{@code <part>Container} (e.g. backendContainer): {@code <project folder>-<part>}, a valid container and image name.</li>
 * </ul>
 */
@Service
public class DetectionService {

    public static final String JAVA_VERSION = "javaVersion";
    /** The port the backend listens on inside its container. */
    public static final String CONTAINER_PORT = "containerPort";
    private static final Pattern CONTAINER = Pattern.compile("^([a-z][A-Za-z0-9]*)Container$");

    public Optional<DetectedValue> detect(String variable, Map<String, String> values) {
        if (JAVA_VERSION.equals(variable)) {
            String dir = firstNonBlank(values.get("backendDir"), values.get("projectDir"));
            if (dir == null) return Optional.empty();
            return JavaVersions.detect(Path.of(dir)).map(d -> new DetectedValue(String.valueOf(d.runtime()),
                    d.source() + " says Java " + d.javaVersion() + (d.runtime() != d.javaVersion() ? " - runs on the Java " + d.runtime() + " image" : "")));
        }
        if (CONTAINER_PORT.equals(variable)) {
            String dir = firstNonBlank(values.get("backendDir"), values.get("projectDir"));
            if (dir == null) return Optional.empty();
            return SpringPorts.detect(Path.of(dir)).map(d -> new DetectedValue(String.valueOf(d.port()),
                    d.source().startsWith("Spring") ? d.source() : "server.port in " + d.source()));
        }
        Matcher container = CONTAINER.matcher(variable);
        if (container.matches()) {
            String folder = firstNonBlank(values.get("projectDir"), values.get("backendDir"), values.get("frontendDir"));
            String base = folder != null ? Path.of(folder).getFileName() == null ? null : Path.of(folder).getFileName().toString()
                    : values.get("appName");
            if (base == null || base.isBlank()) return Optional.empty();
            String name = Slugs.slugify(base, "app") + "-" + Slugs.slugify(container.group(1), "app");
            return Optional.of(new DetectedValue(name, "named after the project folder"));
        }
        return Optional.empty();
    }

    /** Detections for the given variables that can be worked out from {@code values}. */
    public Map<String, DetectedValue> detectAll(Collection<String> variables, Map<String, String> values) {
        Map<String, DetectedValue> out = new LinkedHashMap<>();
        for (String v : variables) detect(v, values).ifPresent(d -> out.put(v, d));
        return out;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }
}
