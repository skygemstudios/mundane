package com.akaal.skygemstudios.dev.mundane.run.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Path variables of {@code /api/runs/{runId}}.
 */
public record RunPath(
        @NotBlank
        @Pattern(regexp = ValidationPatterns.UUID, message = ValidationPatterns.UUID_MESSAGE)
        String runId
) {
}
