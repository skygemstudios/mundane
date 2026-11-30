package com.akaal.skygemstudios.dev.mundane.run.dto;

import java.time.Instant;

/**
 * @param failedStep name of the step that failed, if any
 */
public record RunSummary(String id, String pipelineId, String pipelineName, RunStatus status, Instant startedAt, Instant finishedAt,
                         Long durationMillis, int stepCount, String failedStep,
                         String projectId, String projectName) {
}
