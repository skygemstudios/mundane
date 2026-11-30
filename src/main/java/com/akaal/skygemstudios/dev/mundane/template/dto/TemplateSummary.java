package com.akaal.skygemstudios.dev.mundane.template.dto;

/**
 * @param latestVersion latest published version, null if never published
 */
public record TemplateSummary(
        String name,
        String engine,
        String description,
        String category,
        Integer latestVersion,
        boolean hasDraft
) {
}
