package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * What must be true after the template ran. Paths are relative to the sandbox project folder.
 *
 * @param status           expected step status (default SUCCEEDED)
 * @param syntaxValid      the written file passes its format check (File engine only)
 * @param imageExists      a Docker image that must exist
 * @param containerRunning a Docker container that must be running
 */
public record TestExpectations(
        StepRunStatus status,
        Integer exitCode,
        @Size(max = 50) List<@NotBlank String> fileExists,
        @Size(max = 50) Map<String, @NotBlank String> fileContains,
        Boolean syntaxValid,
        @Size(max = 300) String imageExists,
        @Size(max = 300) String containerRunning,
        @Valid HttpExpectation http,
        @Size(max = 50) List<@NotBlank String> logContains
) {
}
