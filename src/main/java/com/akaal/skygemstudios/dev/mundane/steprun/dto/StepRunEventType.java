package com.akaal.skygemstudios.dev.mundane.steprun.dto;

public enum StepRunEventType {
    /** A line of process output. */
    LOG,
    /** The step run changed status; the final event carries the terminal status. */
    STATUS
}
