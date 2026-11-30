package com.akaal.skygemstudios.dev.mundane.project.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Pattern;

/**
 * Query of {@code POST /api/projects/{id}/runs?pipeline=}. Optional when the project has a single pipeline.
 */
public record ProjectRunQuery(@Pattern(regexp = ValidationPatterns.SLUG, message = "must be a pipeline id") String pipeline) {
}
