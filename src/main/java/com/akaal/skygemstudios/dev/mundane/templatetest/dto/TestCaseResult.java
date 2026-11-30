package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import java.util.List;

public record TestCaseResult(int index, String name, TestRunStatus status, Long durationMillis, List<String> failures) {
}
