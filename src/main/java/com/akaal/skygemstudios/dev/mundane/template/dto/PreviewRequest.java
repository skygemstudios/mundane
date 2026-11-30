package com.akaal.skygemstudios.dev.mundane.template.dto;

import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Sample values used to render a draft for preview. Missing inputs fall back to their defaults.
 *
 * @param inputs values for the template's declared inputs
 * @param vars   pipeline-level variables, e.g. {@code projectDir}
 */
public record PreviewRequest(
        @Size(max = 100) Map<String, Object> inputs,
        @Size(max = 100) Map<String, Object> vars
) {
}
