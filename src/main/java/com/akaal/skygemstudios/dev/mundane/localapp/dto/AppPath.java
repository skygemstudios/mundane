package com.akaal.skygemstudios.dev.mundane.localapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Path variable of {@code /api/apps/{id}}.
 */
public record AppPath(
        @NotBlank
        @Pattern(regexp = "^(pid-[1-9]\\d{0,9}|container-[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127})$", message = "must look like pid-1234 or container-name")
        String id
) {
}
