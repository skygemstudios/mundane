package com.akaal.skygemstudios.dev.mundane.project.dto;

import com.akaal.skygemstudios.dev.mundane.run.dto.RunStatus;

import java.time.Instant;
import java.util.List;

/**
 * One pipeline of a project.
 *
 * @param name             null when the pipeline no longer exists
 * @param missingVariables variables of this pipeline without a value or default
 * @param ready            exists, has steps and no missing variables
 */
public record ProjectPipeline(
        String id,
        String name,
        int stepCount,
        List<String> missingVariables,
        boolean ready,
        RunStatus lastRunStatus,
        Instant lastRunAt,
        String lastRunId
) {
}
