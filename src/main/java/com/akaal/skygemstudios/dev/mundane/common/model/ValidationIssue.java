package com.akaal.skygemstudios.dev.mundane.common.model;

/**
 * A single validation finding.
 *
 * @param severity ERROR blocks publishing, WARNING / INFO are advisory
 * @param field    JSON path of the offending field (e.g. {@code body.script}), may be null
 * @param line     1-based line inside a multi-line field, may be null
 * @param message  what is wrong
 * @param hint     how to fix it, may be null
 */
public record ValidationIssue(Severity severity, String field, Integer line, String message, String hint) {
}
