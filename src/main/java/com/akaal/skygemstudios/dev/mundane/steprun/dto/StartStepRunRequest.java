package com.akaal.skygemstudios.dev.mundane.steprun.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Runs a single template once (the smallest unit of work).
 *
 * @param version a published version number, or {@code draft} to try the current draft
 * @param inputs  values for the template's inputs (defaults apply when missing)
 * @param vars    pipeline-level variables, e.g. {@code projectDir}
 */
public record StartStepRunRequest(
        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = ValidationPatterns.SLUG_MESSAGE)
        String templateName,

        @NotBlank
        @Pattern(regexp = ValidationPatterns.VERSION_OR_DRAFT, message = ValidationPatterns.VERSION_OR_DRAFT_MESSAGE)
        String version,

        @Size(max = 100)
        Map<String, Object> inputs,

        @Size(max = 100)
        Map<String, Object> vars
) {
}
