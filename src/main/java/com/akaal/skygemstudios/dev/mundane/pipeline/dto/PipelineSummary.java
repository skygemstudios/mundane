package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.run.dto.RunStatus;

import java.time.Instant;
import java.util.List;

/**
 * @param stepTemplates template names of the steps, in order (for a compact preview)
 * @param lastRunStatus status of the most recent run, null if never run
 */
public record PipelineSummary(
        String id,
        String name,
        String description,
        List<String> stepTemplates,
        RunStatus lastRunStatus,
        Instant lastRunAt,
        String lastRunId,
        Instant updatedAt
) {
}
