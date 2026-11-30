package com.akaal.skygemstudios.dev.mundane.pipeline.core;

import com.akaal.skygemstudios.dev.mundane.common.yaml.YamlFiles;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Pipelines stored as {@code {dataDir}/pipelines/{id}.yaml}. Files written before ids existed get their id from the file name.
 */
@Component
public class PipelineRepository {

    private final Path root;
    private final YamlFiles files;

    public PipelineRepository(MundaneProperties properties, YamlFiles files) {
        this.root = properties.pipelinesDir();
        this.files = files;
    }

    public Path root() {
        return root;
    }

    public synchronized List<PipelineDefinition> all() {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> list = Files.list(root)) {
            return list.filter(p -> p.getFileName().toString().endsWith(".yaml"))
                    .map(this::read).flatMap(Optional::stream)
                    .sorted(java.util.Comparator.comparing(PipelineDefinition::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized Optional<PipelineDefinition> find(String id) {
        return read(file(id));
    }

    public synchronized boolean exists(String id) {
        return Files.exists(file(id));
    }

    /** True when another pipeline already uses this display name (case-insensitive). */
    public synchronized boolean nameTaken(String name, String exceptId) {
        return all().stream().anyMatch(p -> !p.id().equals(exceptId) && p.name().trim().equalsIgnoreCase(name.trim()));
    }

    public synchronized void save(PipelineDefinition pipeline) {
        files.writeYaml(file(pipeline.id()), pipeline);
    }

    public synchronized void delete(String id) {
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Optional<PipelineDefinition> read(Path file) {
        String fileId = file.getFileName().toString().replaceFirst("\\.yaml$", "");
        return files.readYaml(file, PipelineDefinition.class).map(p -> p.id() == null ? p.withId(fileId) : p);
    }

    private Path file(String id) {
        return root.resolve(id + ".yaml");
    }
}
