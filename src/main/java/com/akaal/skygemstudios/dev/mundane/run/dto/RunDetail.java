package com.akaal.skygemstudios.dev.mundane.run.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * @param pipelineId   id of the pipeline (links / filters)
 * @param pipelineName display name at the time of the run
 * @param projectId    project the run was started for, null when started from the pipeline itself
 * @param rerunOf id of the run this one re-ran, null for a fresh run
 */
public record RunDetail(
        String id,
        String pipelineId,
        String pipelineName,
        RunStatus status,
        Map<String, Object> variables,
        Instant startedAt,
        Instant finishedAt,
        Long durationMillis,
        List<RunStepDetail> steps,
        String message,
        String rerunOf,
        String projectId,
        String projectName
) {

    /** Runs stored before pipelines had ids used the (slug) name as id. */
    public RunDetail withPipelineIdFallback() {
        return pipelineId != null ? this : new RunDetail(id, pipelineName, pipelineName, status, variables, startedAt, finishedAt,
                durationMillis, steps, message, rerunOf, projectId, projectName);
    }
}
