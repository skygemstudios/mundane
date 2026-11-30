package com.akaal.skygemstudios.dev.mundane.detect.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * @param variables the variables to detect (e.g. javaVersion, backendContainer)
 * @param values    the project's current values (e.g. backendDir) used to detect the others
 */
public record DetectRequest(
        @NotNull @Size(max = 100)
        java.util.List<@Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE) String> variables,

        @NotNull @Size(max = 100)
        Map<@Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE) String, @Size(max = 4096) String> values
) {
}
