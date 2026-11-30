package com.akaal.skygemstudios.dev.mundane.engine.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Path variables of {@code /api/engines/{engineId}}.
 */
public record EnginePath(
        @NotBlank
        @Pattern(regexp = ValidationPatterns.ENGINE_ID, message = ValidationPatterns.ENGINE_ID_MESSAGE)
        String engineId
) {
}
