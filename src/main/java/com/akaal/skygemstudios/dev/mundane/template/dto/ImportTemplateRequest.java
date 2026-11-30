package com.akaal.skygemstudios.dev.mundane.template.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Imports a template from its YAML representation; it becomes a new draft.
 */
public record ImportTemplateRequest(
        @NotBlank
        @Size(max = 256 * 1024)
        String yaml
) {
}
