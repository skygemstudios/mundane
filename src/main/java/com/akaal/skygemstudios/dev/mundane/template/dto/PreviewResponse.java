package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;

import java.util.Map;

/**
 * @param rendered   the body after placeholder substitution (e.g. the final script)
 * @param validation rendered-level checks (syntax, working dir exists, tools on PATH...)
 */
public record PreviewResponse(Map<String, Object> rendered, ValidationReport validation) {
}
