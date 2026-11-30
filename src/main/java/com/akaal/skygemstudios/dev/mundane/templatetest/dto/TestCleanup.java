package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Docker objects removed after the test case, whatever its outcome.
 */
public record TestCleanup(@Size(max = 20) List<String> containers, @Size(max = 20) List<String> images) {
}
