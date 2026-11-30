package com.akaal.skygemstudios.dev.mundane.template.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Full template content: a draft or one published version.
 */
public record TemplateDefinition(
        String name,
        int version,
        String engine,
        String description,
        String category,
        TemplateStatus status,
        List<InputDefinition> inputs,
        Map<String, Object> body,
        Instant createdAt,
        Instant updatedAt
) {
}
