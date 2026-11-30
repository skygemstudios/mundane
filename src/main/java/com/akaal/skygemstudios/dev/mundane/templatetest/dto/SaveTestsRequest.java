package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SaveTestsRequest(@NotNull @Size(max = 50) List<@Valid @NotNull TemplateTestCase> tests) {
}
