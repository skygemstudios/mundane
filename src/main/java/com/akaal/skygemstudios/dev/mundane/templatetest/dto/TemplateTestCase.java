package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * One test case of a template.
 *
 * @param projectDir optional sample project copied into the sandbox (the sandbox becomes {@code vars.projectDir})
 */
public record TemplateTestCase(
        @NotBlank @Size(max = 100) String name,
        @Size(max = ValidationPatterns.PATH_MAX) String projectDir,
        @Size(max = 100) Map<String, Object> inputs,
        @Size(max = 50) Map<String, String> vars,
        @Valid @NotNull TestExpectations expect,
        @Valid TestCleanup cleanup
) {
}
