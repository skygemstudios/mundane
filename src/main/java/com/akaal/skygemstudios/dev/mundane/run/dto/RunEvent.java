package com.akaal.skygemstudios.dev.mundane.run.dto;

import java.time.Instant;

/**
 * One server-sent event of {@code GET /api/runs/{runId}/stream}.
 *
 * @param stepIndex index of the step the event belongs to, null for RUN_STATUS
 */
public record RunEvent(
        RunEventType type,
        Instant timestamp,
        Integer stepIndex,
        RunStatus status,
        String stream,
        String line
) {
}
