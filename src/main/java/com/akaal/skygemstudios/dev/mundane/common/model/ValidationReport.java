package com.akaal.skygemstudios.dev.mundane.common.model;

import java.util.List;

/**
 * Result of validating a template definition or a rendered step.
 */
public record ValidationReport(boolean valid, List<ValidationIssue> issues) {
}
