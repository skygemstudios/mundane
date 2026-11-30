package com.akaal.skygemstudios.dev.mundane.engine.dto;

/**
 * @param id      full engine id including version, e.g. {@code command@1}
 */
public record EngineSummary(String id, String name, int version, String description) {
}
