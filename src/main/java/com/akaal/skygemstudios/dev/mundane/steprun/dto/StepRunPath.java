package com.akaal.skygemstudios.dev.mundane.steprun.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Path variables of {@code /api/step-runs/{id}}.
 */
public record StepRunPath(
        @NotBlank
        @Pattern(regexp = ValidationPatterns.UUID, message = ValidationPatterns.UUID_MESSAGE)
        String id
) {
}
