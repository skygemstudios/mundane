package com.akaal.skygemstudios.dev.mundane.template.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Query of {@code GET /api/templates/{name}/diff?from=&to=}.
 */
public record DiffQuery(
        @NotNull @Positive Integer from,
        @NotNull @Positive Integer to
) {

    @AssertTrue(message = "from and to must be different versions")
    boolean isDistinct() {
        return from == null || to == null || !from.equals(to);
    }
}
