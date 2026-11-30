package com.akaal.skygemstudios.dev.mundane.docker.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ImagePath(
        @NotBlank
        @Pattern(regexp = ValidationPatterns.IMAGE_REF, message = ValidationPatterns.IMAGE_REF_MESSAGE)
        String id
) {
}
