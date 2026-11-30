package com.akaal.skygemstudios.dev.mundane.project.dto;

import com.akaal.skygemstudios.dev.mundane.run.dto.RunStatus;

import java.time.Instant;
import java.util.List;

/**
 * @param pipelines the project's pipelines with their own readiness and last run
 * @param variables exactly the variables the pipelines' templates use (each once)
 * @param ready     every pipeline can run
 */
public record ProjectDetail(
        String id,
        String name,
        String description,
        List<ProjectPipeline> pipelines,
        List<ProjectVariable> variables,
        boolean ready,
        RunStatus lastRunStatus,
        Instant lastRunAt,
        String lastRunId,
        Instant createdAt,
        Instant updatedAt
) {
}
