package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Creates a new template; the result is draft version 1.
 */
public record CreateTemplateRequest(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = ValidationPatterns.SLUG_MESSAGE)
        String name,

        @NotBlank
        @Pattern(regexp = ValidationPatterns.ENGINE_ID, message = ValidationPatterns.ENGINE_ID_MESSAGE)
        String engine,

        @Size(max = ValidationPatterns.DESCRIPTION_MAX)
        String description,

        @Size(max = ValidationPatterns.NAME_MAX)
        String category,

        @Size(max = 100)
        List<@Valid @NotNull InputDefinition> inputs,

        @NotNull
        Map<String, Object> body
) {
}
