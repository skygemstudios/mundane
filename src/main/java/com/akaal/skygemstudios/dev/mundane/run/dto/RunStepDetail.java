package com.akaal.skygemstudios.dev.mundane.run.dto;

import java.time.Instant;

/**
 * One step of a run.
 */
public record RunStepDetail(
        int index,
        String name,
        String template,
        String version,
        RunStatus status,
        Integer exitCode,
        Instant startedAt,
        Instant finishedAt,
        String message
) {
}
