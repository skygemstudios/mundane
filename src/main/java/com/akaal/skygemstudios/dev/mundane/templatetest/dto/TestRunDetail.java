package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import java.time.Instant;
import java.util.List;

/**
 * @param version tested version number, or {@code draft}
 */
public record TestRunDetail(String id, String templateName, String version, TestRunStatus status,
                            Instant startedAt, Instant finishedAt, List<TestCaseResult> results) {
}
