package com.akaal.skygemstudios.dev.mundane.run.dto;

public enum RunEventType {
    /** Overall run status changed. */
    RUN_STATUS,
    /** A step changed status (started, succeeded, failed, skipped...). */
    STEP_STATUS,
    /** A log line of the current step. */
    LOG
}
