package com.akaal.skygemstudios.dev.mundane.templatetest.dto;

import java.time.Instant;

/**
 * @param type CASE_STATUS, LOG or RUN_STATUS
 */
public record TestRunEvent(String type, Instant timestamp, Integer caseIndex, TestRunStatus status, String line) {
}
