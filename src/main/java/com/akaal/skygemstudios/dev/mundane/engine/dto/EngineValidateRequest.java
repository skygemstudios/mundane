package com.akaal.skygemstudios.dev.mundane.engine.dto;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Validate an unsaved template body against an engine (used while typing in the editor).
 */
public record EngineValidateRequest(
        @Size(max = 100)
        List<@Valid @NotNull InputDefinition> inputs,

        @NotNull
        Map<String, Object> body
) {
}
