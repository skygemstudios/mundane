package com.akaal.skygemstudios.dev.mundane.run.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DeleteRunsRequest(
        @NotNull
        @Size(min = 1, max = 500)
        List<@NotNull @Pattern(regexp = ValidationPatterns.UUID, message = ValidationPatterns.UUID_MESSAGE) String> ids
) {
}
