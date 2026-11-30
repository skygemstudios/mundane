package com.akaal.skygemstudios.dev.mundane;

import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.engine.EngineRegistry;
import com.akaal.skygemstudios.dev.mundane.engine.command.CommandScriptEngine;
import com.akaal.skygemstudios.dev.mundane.template.TemplateUsage;
import com.akaal.skygemstudios.dev.mundane.template.core.DefaultTemplateService;
import com.akaal.skygemstudios.dev.mundane.template.core.InputResolver;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRenderer;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateRepository;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateValidator;
import jakarta.validation.Validation;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.nio.file.Path;
import java.util.Map;

/**
 * Wires the template core by hand (no Spring context) for fast unit tests.
 */
public final class TestSupport {

    public final EngineRegistry engines = new EngineRegistry(java.util.List.of(new CommandScriptEngine()));
    public final TemplateRenderer renderer = new TemplateRenderer();
    public final InputResolver inputResolver = new InputResolver();
    public final TemplateValidator validator = new TemplateValidator(engines, renderer, inputResolver);
    public final StaticListableBeanFactory beans = new StaticListableBeanFactory();
    public final DefaultTemplateService templates;

    public TestSupport(Path dataDir) {
        TemplateRepository repository = new TemplateRepository(new MundaneProperties(dataDir));
        RequestValidator requestValidator = new RequestValidator(Validation.buildDefaultValidatorFactory().getValidator());
        templates = new DefaultTemplateService(repository, validator, renderer, inputResolver, engines, requestValidator,
                beans.getBeanProvider(TemplateUsage.class));
    }

    public static Map<String, Object> body(String script) {
        return Map.of("shell", "bash", "workingDir", "{{vars.projectDir}}", "script", script);
    }
}
