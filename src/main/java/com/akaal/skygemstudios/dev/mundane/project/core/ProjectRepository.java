package com.akaal.skygemstudios.dev.mundane.project.core;

import com.akaal.skygemstudios.dev.mundane.common.yaml.YamlFiles;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDefinition;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Projects stored as {@code {dataDir}/projects/{id}.yaml}.
 */
@Component
public class ProjectRepository {

    private final Path root;
    private final YamlFiles files;

    public ProjectRepository(MundaneProperties properties, YamlFiles files) {
        this.root = properties.projectsDir();
        this.files = files;
    }

    public synchronized List<ProjectDefinition> all() {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> list = Files.list(root)) {
            return list.filter(p -> p.getFileName().toString().endsWith(".yaml"))
                    .map(p -> files.readYaml(p, ProjectDefinition.class)).flatMap(Optional::stream)
                    .sorted(Comparator.comparing(ProjectDefinition::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized Optional<ProjectDefinition> find(String id) {
        return files.readYaml(file(id), ProjectDefinition.class);
    }

    public synchronized boolean exists(String id) {
        return Files.exists(file(id));
    }

    public synchronized boolean nameTaken(String name, String exceptId) {
        return all().stream().anyMatch(p -> !p.id().equals(exceptId) && p.name().trim().equalsIgnoreCase(name.trim()));
    }

    public synchronized void save(ProjectDefinition project) {
        files.writeYaml(file(project.id()), project);
    }

    public synchronized void delete(String id) {
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path file(String id) {
        return root.resolve(id + ".yaml");
    }
}
