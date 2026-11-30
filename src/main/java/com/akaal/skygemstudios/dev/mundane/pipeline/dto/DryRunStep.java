package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;

import java.util.Map;

/**
 * @param rendered exactly what would be executed (empty when inputs could not be resolved)
 */
public record DryRunStep(int index, String name, String template, String version, String engine,
                         Map<String, Object> rendered, ValidationReport validation) {
}
