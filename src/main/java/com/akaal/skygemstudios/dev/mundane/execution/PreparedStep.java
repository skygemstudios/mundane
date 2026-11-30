package com.akaal.skygemstudios.dev.mundane.execution;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;

import java.util.List;

/**
 * A template ready to execute: inputs resolved, placeholders rendered, pre-run checks done.
 *
 * @param step   null when inputs could not be resolved
 * @param issues input problems + rendered-step checks
 */
public record PreparedStep(TemplateDefinition template, RenderedStep step, List<ValidationIssue> issues) {

    public boolean hasErrors() {
        return step == null || issues.stream().anyMatch(i -> i.severity() == Severity.ERROR);
    }

    public List<ValidationIssue> errors() {
        return issues.stream().filter(i -> i.severity() == Severity.ERROR).toList();
    }

    public List<ValidationIssue> warnings() {
        return issues.stream().filter(i -> i.severity() == Severity.WARNING).toList();
    }

    public static String describe(ValidationIssue i) {
        return (i.field() != null ? i.field() + (i.line() != null ? " (line " + i.line() + ")" : "") + ": " : "") + i.message();
    }
}
