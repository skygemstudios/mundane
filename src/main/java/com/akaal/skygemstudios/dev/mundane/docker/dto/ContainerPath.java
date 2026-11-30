package com.akaal.skygemstudios.dev.mundane.docker.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ContainerPath(
        @NotBlank
        @Pattern(regexp = ValidationPatterns.CONTAINER_REF, message = ValidationPatterns.CONTAINER_REF_MESSAGE)
        String id
) {
}
