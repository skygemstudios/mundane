package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A pipeline-level variable, referenced by steps as {@code {{vars.name}}}.
 */
public record PipelineVariable(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE)
        String name,

        @Size(max = 2000)
        String defaultValue,

        boolean required,

        @Size(max = ValidationPatterns.DESCRIPTION_MAX)
        String description
) {
}
