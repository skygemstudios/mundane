package com.akaal.skygemstudios.dev.mundane.port.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PortPathParam(@NotNull @Min(1) @Max(65535) Integer port) {
}
