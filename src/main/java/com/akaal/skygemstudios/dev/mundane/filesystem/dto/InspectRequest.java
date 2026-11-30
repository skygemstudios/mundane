package com.akaal.skygemstudios.dev.mundane.filesystem.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InspectRequest(
        @NotBlank
        @Size(max = ValidationPatterns.PATH_MAX)
        String path
) {
}
