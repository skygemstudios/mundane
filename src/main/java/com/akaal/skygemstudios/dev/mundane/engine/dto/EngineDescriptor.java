package com.akaal.skygemstudios.dev.mundane.engine.dto;

import java.util.Map;

/**
 * Everything the UI needs to build a template editor for an engine without engine-specific code.
 *
 * @param bodySchema      JSON Schema of the template body
 * @param uiSchema        rendering hints for the auto-generated form (widgets, ordering...)
 * @param guidelines      markdown help text: what the engine does and how to use it
 * @param exampleTemplate example template in YAML
 * @param successRule     human readable rule deciding whether a step run succeeded
 */
public record EngineDescriptor(
        String id,
        String name,
        int version,
        String description,
        Map<String, Object> bodySchema,
        Map<String, Object> uiSchema,
        String guidelines,
        String exampleTemplate,
        String successRule
) {
}
