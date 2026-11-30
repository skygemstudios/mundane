package com.akaal.skygemstudios.dev.mundane.project.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * @param pipelineIds the project's pipelines, in display order (at least one, no duplicates)
 * @param variables   values for the pipelines' required variables; others are ignored, blanks fall back to the pipeline default
 */
public record CreateProjectRequest(
        @NotBlank
        @Size(max = ValidationPatterns.DISPLAY_NAME_MAX)
        @Pattern(regexp = ValidationPatterns.DISPLAY_NAME, message = ValidationPatterns.DISPLAY_NAME_MESSAGE)
        String name,

        @Size(max = ValidationPatterns.DESCRIPTION_MAX)
        String description,

        @NotNull
        @Size(min = 1, max = 20, message = "must contain between 1 and 20 pipelines")
        List<@NotBlank @Pattern(regexp = ValidationPatterns.SLUG, message = "must be a pipeline id") String> pipelineIds,

        @Size(max = 100)
        Map<@Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE) String, @Size(max = 2000) String> variables
) {
}
