package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Path variables of {@code /api/pipelines/{id}}.
 */
public record PipelinePath(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = "must be a pipeline id (e.g. spring-to-docker)")
        String id
) {
}
