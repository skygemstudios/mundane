package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.InputType;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.NodePath;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Definition-level validation shared by all engines:
 * engine exists, inputs are well-formed, body matches the engine's JSON Schema, Mustache parses,
 * every placeholder is declared - followed by the engine's own checks.
 */
@Component
public class TemplateValidator {

    private static final Pattern IDENTIFIER = Pattern.compile(ValidationPatterns.IDENTIFIER);

    private final EngineRegistry engines;
    private final TemplateRenderer renderer;
    private final InputResolver inputResolver;
    private final JsonMapper json = JsonMapper.builder().build();
    private final SchemaRegistry schemaRegistry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    private final Map<String, Schema> schemas = new ConcurrentHashMap<>();

    public TemplateValidator(EngineRegistry engines, TemplateRenderer renderer, InputResolver inputResolver) {
        this.engines = engines;
        this.renderer = renderer;
        this.inputResolver = inputResolver;
    }

    public ValidationReport validate(TemplateContent content) {
        List<ValidationIssue> issues = new ArrayList<>();
        Optional<TemplateEngine> engine = engines.find(content.engine());
        if (engine.isEmpty()) {
            issues.add(issue(Severity.ERROR, "engine", null, "Unknown engine '" + content.engine() + "'",
                    "Available engines: " + engines.all().stream().map(TemplateEngine::id).toList()));
        }

        Set<String> declared = checkInputs(content.inputs(), issues);
        engine.ifPresent(e -> checkSchema(e, content.body(), issues));
        Set<String> used = new HashSet<>();
        checkTexts("body", content.body(), declared, used, issues);
        for (InputDefinition input : content.inputs()) {
            if (input.name() != null && !used.contains(input.name())) {
                issues.add(issue(Severity.WARNING, "inputs", null, "Input '" + input.name() + "' is declared but never used",
                        "Reference it as {{" + input.name() + "}} or remove it"));
            }
        }
        engine.ifPresent(e -> issues.addAll(e.validate(content)));
        return report(issues);
    }

    public ValidationReport validateRendered(RenderedStep step) {
        return report(new ArrayList<>(engines.get(step.engine()).validateRendered(step)));
    }

    public static ValidationReport report(List<ValidationIssue> issues) {
        List<ValidationIssue> sorted = issues.stream()
                .sorted(Comparator.comparing(ValidationIssue::severity)
                        .thenComparing(i -> i.field() == null ? "" : i.field())
                        .thenComparing(i -> i.line() == null ? 0 : i.line()))
                .toList();
        return new ValidationReport(sorted.stream().noneMatch(i -> i.severity() == Severity.ERROR), sorted);
    }

    // ---------------------------------------------------------------------

    private Set<String> checkInputs(List<InputDefinition> inputs, List<ValidationIssue> issues) {
        Set<String> declared = new HashSet<>();
        for (int i = 0; i < inputs.size(); i++) {
            InputDefinition input = inputs.get(i);
            String field = "inputs[" + i + "]";
            if (input.name() == null || !IDENTIFIER.matcher(input.name()).matches()) {
                issues.add(issue(Severity.ERROR, field + ".name", null, "Input name '" + input.name() + "' " + ValidationPatterns.IDENTIFIER_MESSAGE, null));
                continue;
            }
            if (input.name().equals("vars")) {
                issues.add(issue(Severity.ERROR, field + ".name", null, "'vars' is reserved for pipeline variables", null));
            }
            if (!declared.add(input.name())) {
                issues.add(issue(Severity.ERROR, field + ".name", null, "Duplicate input '" + input.name() + "'", null));
            }
            if (input.type() == null) {
                issues.add(issue(Severity.ERROR, field + ".type", null, "Input '" + input.name() + "' needs a type", null));
                continue;
            }
            if (input.type() == InputType.ENUM && (input.options() == null || input.options().isEmpty())) {
                issues.add(issue(Severity.ERROR, field + ".options", null, "Enum input '" + input.name() + "' needs options", null));
            }
            if (input.pattern() != null && !input.pattern().isBlank()) {
                try {
                    Pattern.compile(input.pattern());
                } catch (PatternSyntaxException e) {
                    issues.add(issue(Severity.ERROR, field + ".pattern", null, "Invalid pattern: " + e.getDescription(), null));
                }
            }
            Object def = input.defaultValue();
            if (def != null && !(def instanceof String s && s.isBlank())) {
                try {
                    inputResolver.coerce(input, def);
                } catch (IllegalArgumentException e) {
                    issues.add(issue(Severity.ERROR, field + ".defaultValue", null, "Default of '" + input.name() + "' " + e.getMessage(), null));
                }
            }
        }
        return declared;
    }

    private void checkSchema(TemplateEngine engine, Map<String, Object> body, List<ValidationIssue> issues) {
        Schema schema = schemas.computeIfAbsent(engine.id(), id ->
                schemaRegistry.getSchema(json.writeValueAsString(engine.describe().bodySchema())));
        for (Error error : schema.validate(json.valueToTree(body))) {
            StringBuilder field = new StringBuilder("body");
            NodePath path = error.getInstanceLocation();
            for (int i = 0; i < path.getNameCount(); i++) {
                Object element = path.getElement(i);
                field.append(element instanceof Integer index ? "[" + index + "]" : "." + path.getName(i));
            }
            if (error.getProperty() != null && "required".equals(error.getMessageKey())) {
                field.append('.').append(error.getProperty());
            }
            issues.add(issue(Severity.ERROR, field.toString(), null, error.getMessage().replaceFirst("^\\$[^:]*:\\s*", "").trim(), null));
        }
    }

    private void checkTexts(String path, Object value, Set<String> declared, Set<String> used, List<ValidationIssue> issues) {
        switch (value) {
            case String text -> {
                Optional<TemplateRenderer.ParseError> error = renderer.parseError(text);
                error.ifPresent(e -> issues.add(issue(Severity.ERROR, path, e.line(), "Template syntax error: " + e.message(),
                        "Check that every {{#section}} has a matching {{/section}}")));
                for (Placeholder p : renderer.placeholders(text)) {
                    if (p.isVariable()) {
                        continue;
                    }
                    used.add(p.root());
                    if (!declared.contains(p.root())) {
                        issues.add(issue(Severity.ERROR, path, p.line(), "Placeholder {{" + p.name() + "}} is not a declared input",
                                "Declare an input named '" + p.root() + "' or use {{vars." + p.root() + "}} for a pipeline variable"));
                    }
                }
            }
            case Map<?, ?> map -> map.forEach((k, v) -> checkTexts(path + "." + k, v, declared, used, issues));
            case List<?> list -> {
                for (int i = 0; i < list.size(); i++) checkTexts(path + "[" + i + "]", list.get(i), declared, used, issues);
            }
            case null, default -> {
            }
        }
    }

    private static ValidationIssue issue(Severity severity, String field, Integer line, String message, String hint) {
        return new ValidationIssue(severity, field, line, message, hint);
    }
}
