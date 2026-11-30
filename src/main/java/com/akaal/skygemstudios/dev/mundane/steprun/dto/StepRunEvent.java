package com.akaal.skygemstudios.dev.mundane.steprun.dto;

import java.time.Instant;

/**
 * One server-sent event of {@code GET /api/step-runs/{id}/stream}.
 *
 * @param stream {@code stdout} / {@code stderr} for LOG events, null otherwise
 * @param line   the log line for LOG events, null otherwise
 * @param status the new status for STATUS events, null otherwise
 */
public record StepRunEvent(
        StepRunEventType type,
        Instant timestamp,
        String stream,
        String line,
        StepRunStatus status
) {
}
