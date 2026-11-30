package com.akaal.skygemstudios.dev.mundane.steprun.dto;

import java.time.Instant;
import java.util.Map;

/**
 * @param rendered the body after placeholder substitution, exactly what was executed
 * @param message  short outcome description (e.g. failure reason)
 */
public record StepRunDetail(
        String id,
        String templateName,
        String templateVersion,
        String engine,
        StepRunStatus status,
        Integer exitCode,
        Instant startedAt,
        Instant finishedAt,
        Long durationMillis,
        Map<String, Object> rendered,
        String message
) {
}
