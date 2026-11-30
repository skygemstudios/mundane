package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import java.time.Instant;
import java.util.List;

/**
 * @param id   stable, URL-safe identifier derived from the first name (used in paths, file names and runs)
 * @param name free-text display name, can be changed at any time
 */
public record PipelineDefinition(
        String id,
        String name,
        String description,
        List<PipelineVariable> variables,
        List<PipelineStep> steps,
        Instant createdAt,
        Instant updatedAt
) {

    public PipelineDefinition withId(String newId) {
        return new PipelineDefinition(newId, name, description, variables, steps, createdAt, updatedAt);
    }
}
