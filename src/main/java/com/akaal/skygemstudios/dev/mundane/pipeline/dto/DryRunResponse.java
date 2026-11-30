package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;

import java.util.List;
import java.util.Map;

/**
 * @param valid      true when every step could run
 * @param variables  the resolved variable values
 * @param pipeline   pipeline-level problems (e.g. missing variables)
 */
public record DryRunResponse(boolean valid, Map<String, Object> variables, ValidationReport pipeline, List<DryRunStep> steps) {
}
