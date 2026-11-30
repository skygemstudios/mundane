package com.akaal.skygemstudios.dev.mundane.engine.spi;

import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;

/**
 * Outcome of executing one rendered step.
 */
public record StepRunResult(StepRunStatus status, Integer exitCode, String message) {

    public static StepRunResult of(StepRunStatus status, Integer exitCode, String message) {
        return new StepRunResult(status, exitCode, message);
    }
}
