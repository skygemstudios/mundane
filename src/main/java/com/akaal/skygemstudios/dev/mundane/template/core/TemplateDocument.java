package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;

import java.util.List;
import java.util.Map;

/**
 * The content of a template without lifecycle data (version, status, timestamps).
 * Shape of built-in template files, imports and diffs.
 */
public record TemplateDocument(String name, String engine, String description, String category,
                               List<InputDefinition> inputs, Map<String, Object> body) {
}
