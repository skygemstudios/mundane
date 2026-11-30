package com.akaal.skygemstudios.dev.mundane.run.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * Filters of {@code GET /api/runs}.
 */
public record RunQuery(
        @Pattern(regexp = ValidationPatterns.SLUG, message = "must be a pipeline id")
        String pipeline,

        RunStatus status,

        @Pattern(regexp = ValidationPatterns.SLUG, message = "must be a project id")
        String project,

        @Min(1) @Max(500)
        Integer limit
) {
}
