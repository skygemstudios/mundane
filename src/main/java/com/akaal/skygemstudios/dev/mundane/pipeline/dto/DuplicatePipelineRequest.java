package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DuplicatePipelineRequest(
        @NotBlank
        @Size(max = ValidationPatterns.DISPLAY_NAME_MAX)
        @Pattern(regexp = ValidationPatterns.DISPLAY_NAME, message = ValidationPatterns.DISPLAY_NAME_MESSAGE)
        String newName
) {
}
