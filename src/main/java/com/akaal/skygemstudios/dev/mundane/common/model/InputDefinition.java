package com.akaal.skygemstudios.dev.mundane.common.model;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * An input a template declares; referenced in the template body as {@code {{name}}}.
 */
public record InputDefinition(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE)
        String name,

        @NotNull
        InputType type,

        Object defaultValue,

        boolean required,

        @Size(max = ValidationPatterns.DESCRIPTION_MAX)
        String description,

        @Size(max = 500)
        String pattern,

        @Size(max = 100)
        List<@NotBlank @Size(max = 200) String> options
) {
}
