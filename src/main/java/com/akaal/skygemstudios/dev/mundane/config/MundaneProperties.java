package com.akaal.skygemstudios.dev.mundane.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

/**
 * @param dataDir folder holding templates, pipelines and run history (default {@code ~/.easy-docker})
 */
@Validated
@ConfigurationProperties("mundane")
public record MundaneProperties(@NotNull Path dataDir) {

    public Path templatesDir() {
        return dataDir.resolve("templates");
    }

    public Path stepRunsDir() {
        return dataDir.resolve("step-runs");
    }

    public Path projectsDir() {
        return dataDir.resolve("projects");
    }

    public Path pipelinesDir() {
        return dataDir.resolve("pipelines");
    }

    public Path runsDir() {
        return dataDir.resolve("runs");
    }

    public Path testRunsDir() {
        return dataDir.resolve("test-runs");
    }
}
