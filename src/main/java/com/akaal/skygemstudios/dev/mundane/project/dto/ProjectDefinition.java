package com.akaal.skygemstudios.dev.mundane.project.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A project: one or more pipelines plus the values of the variables those pipelines' templates use.
 *
 * @param pipelineIds pipelines of the project, in display order
 * @param pipelineId  legacy single pipeline (files written before projects had several); read only
 * @param variables   only variables some pipeline requires are kept
 */
public record ProjectDefinition(
        String id,
        String name,
        String description,
        List<String> pipelineIds,
        @JsonInclude(JsonInclude.Include.NON_NULL) String pipelineId,
        Map<String, String> variables,
        Instant createdAt,
        Instant updatedAt
) {

    /** Pipelines, upgrading legacy single-pipeline projects. */
    public List<String> pipelines() {
        if (pipelineIds != null && !pipelineIds.isEmpty()) return pipelineIds;
        return pipelineId == null ? List.of() : List.of(pipelineId);
    }

    public static ProjectDefinition of(String id, String name, String description, List<String> pipelineIds,
                                       Map<String, String> variables, Instant createdAt, Instant updatedAt) {
        return new ProjectDefinition(id, name, description, List.copyOf(pipelineIds), null, variables, createdAt, updatedAt);
    }
}
