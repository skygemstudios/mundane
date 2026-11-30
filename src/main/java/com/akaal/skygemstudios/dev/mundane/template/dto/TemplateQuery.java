package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Optional filters of {@code GET /api/templates}.
 */
public record TemplateQuery(
        @Pattern(regexp = ValidationPatterns.ENGINE_ID, message = ValidationPatterns.ENGINE_ID_MESSAGE)
        String engine,

        @Size(max = ValidationPatterns.NAME_MAX)
        String category,

        @Size(max = 100)
        String q
) {
}
