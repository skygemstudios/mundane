package com.akaal.skygemstudios.dev.mundane.template.dto;

/**
 * @param unifiedDiff unified diff of the two versions' YAML
 */
public record TemplateDiff(String name, int fromVersion, int toVersion, String unifiedDiff) {
}
