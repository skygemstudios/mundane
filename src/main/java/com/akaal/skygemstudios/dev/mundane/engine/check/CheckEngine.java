package com.akaal.skygemstudios.dev.mundane.engine.check;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * {@code check@1}: proves the deployment works - an HTTP endpoint answers, or a container is (healthy and) running.
 */
@Component
public class CheckEngine implements TemplateEngine {

    public static final String ID = "check@1";
    private static final Pattern STATUSES = Pattern.compile("^(any|[1-5]\\d\\d(\\s*,\\s*[1-5]\\d\\d)*)$");

    private final DockerCli docker;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final EngineDescriptor descriptor;

    public CheckEngine(DockerCli docker) {
        this.docker = docker;
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("kind", Map.of("type", "string", "title", "Check", "enum", List.of("http", "container"), "default", "http"));
        properties.put("url", Map.of("type", "string", "title", "URL (http)", "default", "http://localhost:{{vars.port}}/"));
        properties.put("expectedStatus", Map.of("type", "string", "title", "Expected HTTP status (http)", "default", "200",
                "description", "Comma separated, e.g. 200,404 - or 'any' for any answer"));
        properties.put("container", Map.of("type", "string", "title", "Container (container)", "default", "{{vars.appName}}"));
        // integer or a placeholder such as "{{retries}}" (checked after rendering)
        properties.put("retries", Map.of("type", List.of("integer", "string"), "title", "Attempts", "default", 15));
        properties.put("delaySeconds", Map.of("type", List.of("integer", "string"), "title", "Seconds between attempts", "default", 2));
        properties.put("requestTimeoutSeconds", Map.of("type", "integer", "title", "Request timeout (seconds)", "minimum", 1, "maximum", 300, "default", 5));
        descriptor = new EngineDescriptor(ID, "Check", 1,
                "Verifies a deployment: an HTTP endpoint answers with the expected status, or a container is running and healthy.",
                Map.of("type", "object", "required", List.of("kind"), "additionalProperties", false, "properties", properties),
                Map.of("ui:order", List.of("kind", "url", "expectedStatus", "container", "retries", "delaySeconds", "requestTimeoutSeconds")),
                """
                        ## Check

                        Retries until the check passes or the attempts run out - apps need a few seconds to start.

                        ### Kinds
                        - **http**: `GET <url>` must answer with one of *Expected HTTP status* (`any` accepts every answer).
                        - **container**: the container must be `running`, and `healthy` when its image defines a HEALTHCHECK.

                        Put it at the end of a pipeline to prove the deployment really works.
                        """,
                """
                        name: http-health-check
                        engine: check@1
                        inputs:
                          - name: path
                            type: STRING
                            defaultValue: /
                        body:
                          kind: http
                          url: "http://localhost:{{vars.port}}{{path}}"
                          expectedStatus: "200"
                          retries: 15
                          delaySeconds: 2
                        """,
                "The check passed within the given attempts");
    }

    @Override
    public EngineDescriptor describe() {
        return descriptor;
    }

    @Override
    public List<ValidationIssue> validate(TemplateContent content) {
        return List.of();
    }

    @Override
    public List<ValidationIssue> validateRendered(RenderedStep step) {
        List<ValidationIssue> issues = new ArrayList<>();
        Map<String, Object> b = step.body();
        if (number(b.get("retries"), -1) < 1 || number(b.get("retries"), -1) > 500) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.retries", null, "Attempts must be a number between 1 and 500", null));
        }
        if (number(b.get("delaySeconds"), -1) < 0 || number(b.get("delaySeconds"), -1) > 300) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.delaySeconds", null, "Seconds between attempts must be between 0 and 300", null));
        }
        if ("container".equals(b.get("kind"))) {
            if (String.valueOf(b.getOrDefault("container", "")).isBlank()) {
                issues.add(new ValidationIssue(Severity.ERROR, "body.container", null, "Container name is empty", null));
            }
            DockerCli.Status status = docker.status();
            if (!status.available()) issues.add(new ValidationIssue(Severity.ERROR, null, null, status.message(), null));
        } else {
            String url = String.valueOf(b.getOrDefault("url", ""));
            try {
                URI uri = URI.create(url);
                if (uri.getScheme() == null || !Set.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException e) {
                issues.add(new ValidationIssue(Severity.ERROR, "body.url", null, "Invalid URL '" + url + "'", "Use e.g. http://localhost:8080/"));
            }
            if (!STATUSES.matcher(String.valueOf(b.getOrDefault("expectedStatus", "200")).trim()).matches()) {
                issues.add(new ValidationIssue(Severity.ERROR, "body.expectedStatus", null,
                        "Expected status must be 'any' or a comma separated list of HTTP codes", null));
            }
        }
        return issues;
    }

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Map<String, Object> b = step.body();
        int retries = number(b.get("retries"), 15);
        Duration delay = Duration.ofSeconds(number(b.get("delaySeconds"), 2));
        boolean container = "container".equals(b.get("kind"));
        for (int attempt = 1; attempt <= retries; attempt++) {
            if (context.isCancelled()) return StepRunResult.of(StepRunStatus.CANCELLED, null, "Cancelled by user");
            String outcome = container ? checkContainer(b) : checkHttp(b);
            boolean passed = outcome.startsWith("OK");
            context.log(passed ? ExecutionContext.STDOUT : ExecutionContext.STDERR, "Attempt " + attempt + "/" + retries + ": " + outcome);
            if (passed) return StepRunResult.of(StepRunStatus.SUCCEEDED, null, outcome);
            if (attempt < retries && !ProcessRunner.sleep(delay, context)) {
                return StepRunResult.of(StepRunStatus.CANCELLED, null, "Cancelled by user");
            }
        }
        return StepRunResult.of(StepRunStatus.FAILED, null, "Check did not pass after " + retries + " attempts");
    }

    private static int number(Object value, int fallback) {
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String checkHttp(Map<String, Object> b) {
        String url = String.valueOf(b.get("url"));
        String expected = String.valueOf(b.getOrDefault("expectedStatus", "200")).trim();
        long timeout = b.get("requestTimeoutSeconds") instanceof Number n ? n.longValue() : 5;
        try {
            HttpResponse<Void> response = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeout)).GET().build(),
                    HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            Set<Integer> accepted = expected.equals("any") ? Set.of()
                    : Arrays.stream(expected.split(",")).map(String::trim).map(Integer::valueOf).collect(Collectors.toSet());
            boolean ok = accepted.isEmpty() || accepted.contains(status);
            return (ok ? "OK " : "") + "GET " + url + " -> HTTP " + status + (ok ? "" : " (expected " + expected + ")");
        } catch (java.io.IOException e) {
            return "GET " + url + " -> " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted";
        }
    }

    private String checkContainer(Map<String, Object> b) {
        String name = String.valueOf(b.get("container"));
        Optional<String[]> state = docker.containerState(name);
        if (state.isEmpty()) return "container " + name + " does not exist";
        String[] s = state.get();
        String status = s[0];
        String health = s.length > 2 ? s[1] : "";
        boolean ok = status.equals("running") && (health.isEmpty() || health.equals("healthy"));
        return (ok ? "OK " : "") + "container " + name + " is " + status + (health.isEmpty() ? "" : " (" + health + ")");
    }
}
