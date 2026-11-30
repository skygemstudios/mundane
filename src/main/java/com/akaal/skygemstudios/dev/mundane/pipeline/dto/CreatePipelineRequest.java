package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreatePipelineRequest(
        @NotBlank
        @Size(max = ValidationPatterns.DISPLAY_NAME_MAX)
        @Pattern(regexp = ValidationPatterns.DISPLAY_NAME, message = ValidationPatterns.DISPLAY_NAME_MESSAGE)
        String name,

        @Size(max = ValidationPatterns.DESCRIPTION_MAX)
        String description,

        /** Ignored - pipelines no longer declare variables; projects provide every value. Kept for older clients. */
        @Size(max = 50)
        List<@Valid @NotNull PipelineVariable> variables,

        @Size(max = 100)
        List<@Valid @NotNull PipelineStep> steps
) {
}
