package com.akaal.skygemstudios.dev.mundane.engine.docker;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Helpers shared by the Docker engines.
 */
final class DockerEngineSupport {

    static final Pattern IMAGE_TAG = Pattern.compile("^[a-z0-9]+([._-][a-z0-9]+)*(:[0-9]+)?(/[a-z0-9]+([._-][a-z0-9]+)*)*(:[A-Za-z0-9_][A-Za-z0-9_.-]{0,127})?(@sha256:[a-f0-9]{64})?$");
    static final Pattern CONTAINER_NAME = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9_.-]*$");
    static final Pattern PORT_MAPPING = Pattern.compile("^((\\d{1,3}\\.){3}\\d{1,3}:)?(\\d{1,5}):(\\d{1,5})(/(tcp|udp))?$");
    static final Pattern ENV_KEY = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");

    private DockerEngineSupport() {
    }

    static Optional<ValidationIssue> dockerUnavailable(DockerCli docker) {
        DockerCli.Status status = docker.status();
        return status.available() ? Optional.empty()
                : Optional.of(new ValidationIssue(Severity.ERROR, null, null, status.message(), "Install / start Docker Desktop"));
    }

    static ValidationIssue issue(Severity severity, String field, String message) {
        return new ValidationIssue(severity, field, null, message, null);
    }

    static String string(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    static List<String> strings(Map<String, Object> body, String key) {
        List<String> out = new ArrayList<>();
        if (body.get(key) instanceof List<?> list) {
            list.stream().map(String::valueOf).map(String::trim).filter(s -> !s.isEmpty()).forEach(out::add);
        }
        return out;
    }

    static Map<String, String> map(Map<String, Object> body, String key) {
        Map<String, String> out = new LinkedHashMap<>();
        if (body.get(key) instanceof Map<?, ?> m) m.forEach((k, v) -> out.put(String.valueOf(k), String.valueOf(v)));
        return out;
    }

    static int integer(Map<String, Object> body, String key, int fallback) {
        return body.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    static boolean bool(Map<String, Object> body, String key) {
        return Boolean.TRUE.equals(body.get(key)) || "true".equals(String.valueOf(body.get(key)));
    }

    static boolean portFree(int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(false);
            socket.bind(new InetSocketAddress("0.0.0.0", port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Maps a finished CLI process to a step result. */
    static StepRunResult result(ProcessRunner.Outcome outcome, String what) {
        if (outcome.timedOut()) return StepRunResult.of(StepRunStatus.TIMED_OUT, null, what + " timed out");
        if (outcome.cancelled()) return StepRunResult.of(StepRunStatus.CANCELLED, outcome.exitCode(), "Cancelled by user");
        return outcome.exitCode() == 0 ? null : StepRunResult.of(StepRunStatus.FAILED, outcome.exitCode(), what + " failed with exit code " + outcome.exitCode());
    }

    static Map<String, Object> props(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
}
