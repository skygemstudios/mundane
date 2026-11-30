package com.akaal.skygemstudios.dev.mundane.project.dto;

import java.util.List;

/**
 * One variable of a project, as required by its pipelines.
 *
 * @param value        the project's own value, null when it relies on the default
 * @param defaultValue the default declared by the first pipeline that declares one
 * @param usedBy       "pipeline › step" entries that use it
 * @param pipelineIds  pipelines that need it
 * @param detectedFrom where Mundane found {@code defaultValue} when it detected it (e.g. "pom.xml says Java 25"), null otherwise
 * @param missing      neither a value nor a default exists
 */
public record ProjectVariable(String name, String value, String defaultValue, String description, List<String> usedBy,
                              List<String> pipelineIds, String detectedFrom, boolean missing) {
}
