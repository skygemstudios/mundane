package com.akaal.skygemstudios.dev.mundane.execution;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.template.core.DefaultTemplateService;
import com.akaal.skygemstudios.dev.mundane.template.core.InputResolver;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRenderer;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateValidator;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a template + raw input values + variables into an executable {@link PreparedStep}.
 * Shared by single step runs, pipeline runs and template tests so they behave identically.
 */
@Component
public class StepPreparer {

    private final DefaultTemplateService templates;
    private final InputResolver inputResolver;
    private final TemplateValidator validator;
    private final TemplateRenderer renderer;
    private final EngineRegistry engines;

    public StepPreparer(DefaultTemplateService templates, InputResolver inputResolver, TemplateValidator validator,
                        TemplateRenderer renderer, EngineRegistry engines) {
        this.templates = templates;
        this.inputResolver = inputResolver;
        this.validator = validator;
        this.renderer = renderer;
        this.engines = engines;
    }

    /**
     * @param rawInputs       input values; strings may reference {@code {{vars.x}}}
     * @param vars            pipeline variables
     * @param timeoutOverride replaces the body's {@code timeoutSeconds} when the engine has one
     */
    public PreparedStep prepare(TemplateDefinition template, Map<String, Object> rawInputs, Map<String, Object> vars, Integer timeoutOverride) {
        Map<String, Object> safeVars = vars == null ? Map.of() : vars;
        Map<String, Object> inputs = new LinkedHashMap<>();
        if (rawInputs != null) {
            rawInputs.forEach((k, v) -> inputs.put(k, v instanceof String s ? renderer.renderText(s, Map.of("vars", safeVars)) : v));
        }
        InputResolver.Resolution resolution = inputResolver.resolve(template.inputs(), inputs);
        List<ValidationIssue> issues = new ArrayList<>(resolution.issues());
        if (resolution.hasErrors()) {
            return new PreparedStep(template, null, issues);
        }
        RenderedStep step = templates.render(template, resolution.values(), safeVars);
        if (timeoutOverride != null && engineHas(template.engine(), "timeoutSeconds")) {
            Map<String, Object> body = new LinkedHashMap<>(step.body());
            body.put("timeoutSeconds", timeoutOverride);
            step = new RenderedStep(step.engine(), body);
        }
        issues.addAll(validator.validateRendered(step).issues());
        return new PreparedStep(template, step, issues);
    }

    /** Renders variable values that reference other variables (e.g. a step var "{{vars.projectDir}}/api"). */
    public Map<String, Object> mergeVars(Map<String, Object> base, Map<String, String> overrides) {
        Map<String, Object> merged = new LinkedHashMap<>(base);
        if (overrides != null) {
            overrides.forEach((k, v) -> merged.put(k, renderer.renderText(v == null ? "" : v, Map.of("vars", base))));
        }
        return merged;
    }

    private boolean engineHas(String engine, String property) {
        return engines.find(engine)
                .map(e -> e.describe().bodySchema().get("properties"))
                .filter(p -> p instanceof Map<?, ?> m && m.containsKey(property))
                .isPresent();
    }
}
