package com.akaal.skygemstudios.dev.mundane.common.process;

import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Runs external processes (shell scripts, docker CLI) with the extended PATH, a timeout and cancellation.
 */
public final class ProcessRunner {

    private ProcessRunner() {
    }

    /** Result of a streamed process. */
    public record Outcome(int exitCode, boolean timedOut, boolean cancelled) {
    }

    /** Result of a captured (short) process. */
    public record Captured(int exitCode, String stdout, String stderr, boolean timedOut) {

        public boolean ok() {
            return exitCode == 0 && !timedOut;
        }

        public String output() {
            return (stdout + (stderr.isBlank() ? "" : "\n" + stderr)).trim();
        }
    }

    /**
     * Runs a command and streams stdout / stderr line by line into the execution context.
     */
    public static Outcome stream(List<String> command, Path workingDir, Map<String, String> env, Duration timeout,
                                 ExecutionContext context) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        if (workingDir != null) builder.directory(workingDir.toFile());
        ShellEnvironment.apply(builder.environment());
        if (env != null) builder.environment().putAll(env);
        Process process = builder.start();
        process.getOutputStream().close();
        context.onCancel(() -> stop(process));

        Thread out = Thread.ofVirtual().start(() -> pump(process.getInputStream(), line -> context.log(ExecutionContext.STDOUT, line)));
        Thread err = Thread.ofVirtual().start(() -> pump(process.getErrorStream(), line -> context.log(ExecutionContext.STDERR, line)));

        boolean finished = process.waitFor(timeout.toSeconds(), TimeUnit.SECONDS);
        if (!finished) {
            stop(process);
            process.waitFor(5, TimeUnit.SECONDS);
        }
        out.join(2000);
        err.join(2000);
        int exit = process.isAlive() ? -1 : process.exitValue();
        return new Outcome(exit, !finished, context.isCancelled());
    }

    /**
     * Runs a short command and captures its output. Never throws: failures to start become exit code -1.
     */
    public static Captured capture(List<String> command, Path workingDir, Duration timeout) {
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            if (workingDir != null) builder.directory(workingDir.toFile());
            ShellEnvironment.apply(builder.environment());
            Process process = builder.start();
            process.getOutputStream().close();
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            Thread t1 = Thread.ofVirtual().start(() -> pump(process.getInputStream(), l -> append(out, l)));
            Thread t2 = Thread.ofVirtual().start(() -> pump(process.getErrorStream(), l -> append(err, l)));
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                stop(process);
            }
            t1.join(2000);
            t2.join(2000);
            return new Captured(finished ? process.exitValue() : -1, out.toString(), err.toString(), !finished);
        } catch (IOException e) {
            return new Captured(-1, "", e.getMessage(), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Captured(-1, "", "interrupted", false);
        }
    }

    private static synchronized void append(StringBuilder sb, String line) {
        synchronized (sb) {
            sb.append(line).append('\n');
        }
    }

    public static void pump(InputStream stream, Consumer<String> sink) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sink.accept(line);
            }
        } catch (IOException ignored) {
            // stream closed because the process was stopped
        }
    }

    /** Graceful stop of a process and its children, forced after 3 seconds. */
    public static void stop(Process process) {
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
        process.onExit().orTimeout(3, TimeUnit.SECONDS).exceptionally(t -> {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            return process;
        });
    }

    /** Sleeps in small slices so cancellation is noticed quickly. Returns false when cancelled. */
    public static boolean sleep(Duration duration, ExecutionContext context) {
        long end = System.nanoTime() + duration.toNanos();
        while (System.nanoTime() < end) {
            if (context.isCancelled()) return false;
            try {
                Thread.sleep(Math.min(100, Math.max(1, (end - System.nanoTime()) / 1_000_000)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return !context.isCancelled();
    }
}
