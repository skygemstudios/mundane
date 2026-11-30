package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Path variables of {@code /api/templates/{name}/versions/{version}}.
 * The version is kept as text so a non-numeric value becomes a validation error rather than a parse failure.
 */
public record TemplateVersionPath(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = ValidationPatterns.SLUG_MESSAGE)
        String name,

        @NotBlank
        @Pattern(regexp = ValidationPatterns.VERSION, message = ValidationPatterns.VERSION_MESSAGE)
        String version
) {

    /** Only call after validation. */
    public int versionNumber() {
        return Integer.parseInt(version);
    }
}
