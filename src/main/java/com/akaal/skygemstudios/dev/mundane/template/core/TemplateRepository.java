package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Templates stored as YAML files:
 * <pre>
 * {dataDir}/templates/{name}/draft.yaml
 * {dataDir}/templates/{name}/versions/{n}.yaml
 * </pre>
 * Blocking I/O - callers run it on a bounded elastic scheduler. Writes are all-or-nothing (temp file + move).
 */
@Component
public class TemplateRepository {

    private final Path root;
    private final YAMLMapper yaml = YAMLMapper.builder()
            .enable(YAMLWriteFeature.MINIMIZE_QUOTES)
            .enable(YAMLWriteFeature.LITERAL_BLOCK_STYLE)
            .disable(YAMLWriteFeature.WRITE_DOC_START_MARKER)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public TemplateRepository(MundaneProperties properties) {
        this.root = properties.templatesDir();
    }

    public Path root() {
        return root;
    }

    public synchronized List<String> names() {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> dirs = Files.list(root)) {
            return dirs.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized boolean exists(String name) {
        return Files.isDirectory(root.resolve(name));
    }

    public synchronized Optional<TemplateDefinition> draft(String name) {
        return read(root.resolve(name).resolve("draft.yaml"));
    }

    public synchronized List<TemplateDefinition> versions(String name) {
        Path dir = root.resolve(name).resolve("versions");
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().matches("\\d+\\.yaml"))
                    .map(this::read).flatMap(Optional::stream)
                    .sorted(Comparator.comparingInt(TemplateDefinition::version).reversed())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized Optional<TemplateDefinition> version(String name, int version) {
        return read(root.resolve(name).resolve("versions").resolve(version + ".yaml"));
    }

    public synchronized int latestVersion(String name) {
        return versions(name).stream().mapToInt(TemplateDefinition::version).max().orElse(0);
    }

    public synchronized void saveDraft(TemplateDefinition draft) {
        write(root.resolve(draft.name()).resolve("draft.yaml"), draft);
    }

    public synchronized void deleteDraft(String name) {
        delete(root.resolve(name).resolve("draft.yaml"));
    }

    public synchronized void saveVersion(TemplateDefinition version) {
        write(root.resolve(version.name()).resolve("versions").resolve(version.version() + ".yaml"), version);
    }

    public synchronized void deleteTemplate(String name) {
        Path dir = root.resolve(name);
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(TemplateRepository::delete);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized boolean isVerified(String name, int version) {
        return Files.exists(root.resolve(name).resolve("verified").resolve(version + ".json"));
    }

    public synchronized void markVerified(String name, int version, String json) {
        try {
            Path file = root.resolve(name).resolve("verified").resolve(version + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path testsFile(String name) {
        return root.resolve(name).resolve("tests.yaml");
    }

    public String toYaml(Object value) {
        return yaml.writeValueAsString(value);
    }

    public <T> T fromYaml(String text, Class<T> type) {
        return yaml.readValue(text, type);
    }

    private Optional<TemplateDefinition> read(Path file) {
        if (!Files.isRegularFile(file)) return Optional.empty();
        try {
            return Optional.of(yaml.readValue(Files.readString(file), TemplateDefinition.class));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void write(Path file, TemplateDefinition definition) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), ".tmp-", ".yaml");
            Files.writeString(tmp, toYaml(definition));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
