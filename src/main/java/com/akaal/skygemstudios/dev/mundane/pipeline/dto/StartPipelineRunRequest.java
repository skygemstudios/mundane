package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * @param variables values for the pipeline variables; missing ones fall back to their defaults
 */
public record StartPipelineRunRequest(
        @Size(max = 50)
        Map<@Size(max = 64) String, Object> variables
) {
}
