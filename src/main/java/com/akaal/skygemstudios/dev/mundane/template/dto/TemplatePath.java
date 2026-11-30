package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Path variables of {@code /api/templates/{name}}.
 */
public record TemplatePath(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = ValidationPatterns.SLUG_MESSAGE)
        String name
) {
}
