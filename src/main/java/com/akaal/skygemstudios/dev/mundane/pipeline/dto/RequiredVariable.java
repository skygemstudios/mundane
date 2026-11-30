package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import java.util.List;

/**
 * A variable the pipeline's steps actually use ({@code {{vars.name}}} in a template, a step input or a step override).
 *
 * @param description  from the pipeline's variable declaration, if any
 * @param defaultValue from the pipeline's variable declaration, if any
 * @param usedBy       names of the steps that use it
 */
public record RequiredVariable(String name, String description, String defaultValue, List<String> usedBy) {
}
