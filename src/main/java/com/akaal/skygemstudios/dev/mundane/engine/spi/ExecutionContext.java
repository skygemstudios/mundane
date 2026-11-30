package com.akaal.skygemstudios.dev.mundane.engine.spi;

/**
 * Given to an engine while it executes a step: where to send output and how to learn about cancellation.
 */
public interface ExecutionContext {

    String STDOUT = "stdout";
    String STDERR = "stderr";
    /** Messages from Mundane itself (not from the executed process). */
    String SYSTEM = "system";

    void log(String stream, String line);

    boolean isCancelled();

    /** Registers an action run when the user cancels the step (e.g. kill the process). Runs immediately if already cancelled. */
    void onCancel(Runnable action);
}
