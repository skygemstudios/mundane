package com.akaal.skygemstudios.dev.mundane.engine.spi;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;

import java.util.List;
import java.util.Map;

/**
 * The parts of a template an engine cares about (saved or not).
 */
public record TemplateContent(String engine, List<InputDefinition> inputs, Map<String, Object> body) {

    public TemplateContent {
        inputs = inputs == null ? List.of() : inputs;
        body = body == null ? Map.of() : body;
    }
}
