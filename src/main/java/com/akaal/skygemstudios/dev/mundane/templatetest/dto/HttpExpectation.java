package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HttpExpectation(@NotBlank @Size(max = 2000) String url, @NotNull @Min(100) @Max(599) Integer status) {
}
