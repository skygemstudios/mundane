package com.akaal.skygemstudios.dev.mundane.engine.docker;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.process.ProcessRunner;
import com.akaal.skygemstudios.dev.mundane.detect.JavaVersions;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.akaal.skygemstudios.dev.mundane.engine.docker.DockerEngineSupport.*;

/**
 * {@code docker-build@1}: builds an image with {@code docker build}.
 */
@Component
public class DockerBuildEngine implements TemplateEngine {

    public static final String ID = "docker-build@1";

    private final DockerCli docker;
    private final EngineDescriptor descriptor = new EngineDescriptor(ID, "Docker Build", 1,
            "Builds a Docker image from a Dockerfile and checks that the image exists afterwards.",
            Map.of("type", "object", "required", List.of("context", "tag"), "additionalProperties", false,
                    "properties", props(
                            "context", Map.of("type", "string", "title", "Build context", "minLength", 1, "default", "{{vars.projectDir}}",
                                    "description", "Folder sent to Docker (absolute path)"),
                            "dockerfile", Map.of("type", "string", "title", "Dockerfile", "default", "Dockerfile",
                                    "description", "Path of the Dockerfile, relative to the context"),
                            "tag", Map.of("type", "string", "title", "Image tag", "minLength", 1, "default", "{{vars.appName}}:latest"),
                            "buildArgs", Map.of("type", "object", "title", "Build arguments", "additionalProperties", Map.of("type", "string")),
                            "platform", Map.of("type", "string", "title", "Platform", "description", "e.g. linux/amd64 (empty = native)"),
                            "noCache", Map.of("type", "boolean", "title", "Do not use the build cache", "default", false),
                            "pull", Map.of("type", "boolean", "title", "Always pull newer base images", "default", false),
                            "timeoutSeconds", Map.of("type", "integer", "title", "Timeout (seconds)", "minimum", 1, "maximum", 86400, "default", 1800))),
            Map.of("ui:order", List.of("context", "dockerfile", "tag", "buildArgs", "platform", "noCache", "pull", "timeoutSeconds")),
            """
                    ## Docker Build

                    Runs `docker build -t <tag> -f <dockerfile> <context>` with plain progress output.

                    ### Checks before it runs
                    - Docker is installed and running.
                    - The context folder and the Dockerfile exist.
                    - The tag is a valid image reference (lower-case, e.g. `my-app:1.0`).

                    The step **succeeds** when the build exits with 0 and `docker image inspect <tag>` finds the image.

                    ### Tip
                    Combine with a *File* step that writes the Dockerfile, and a *Docker Run* step that starts it.
                    """,
            """
                    name: docker-build
                    engine: docker-build@1
                    body:
                      context: "{{vars.projectDir}}"
                      dockerfile: Dockerfile
                      tag: "{{vars.appName}}:latest"
                    """,
            "docker build exited with 0 and the image exists");

    public DockerBuildEngine(DockerCli docker) {
        this.docker = docker;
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
        dockerUnavailable(docker).ifPresent(issues::add);
        Map<String, Object> b = step.body();
        String context = string(b, "context");
        if (context.isEmpty() || !Path.of(context).isAbsolute()) {
            issues.add(issue(Severity.ERROR, "body.context", "Build context must be an absolute path: '" + context + "'"));
        } else if (!Files.isDirectory(Path.of(context))) {
            issues.add(issue(Severity.ERROR, "body.context", "Build context does not exist: " + context));
        } else if (!Files.isRegularFile(dockerfile(b))) {
            issues.add(new ValidationIssue(Severity.ERROR, "body.dockerfile", null, "Dockerfile not found: " + dockerfile(b),
                    "Add a File step that writes it before this step"));
        } else {
            javaMismatch(Path.of(context), dockerfile(b)).ifPresent(issues::add);
        }
        if (!IMAGE_TAG.matcher(string(b, "tag")).matches()) {
            issues.add(issue(Severity.ERROR, "body.tag", "Invalid image tag '" + string(b, "tag") + "' (use lower-case, e.g. my-app:latest)"));
        }
        map(b, "buildArgs").keySet().stream().filter(k -> !ENV_KEY.matcher(k).matches())
                .forEach(k -> issues.add(issue(Severity.ERROR, "body.buildArgs", "Invalid build argument name '" + k + "'")));
        return issues;
    }

    /**
     * A jar compiled for a newer Java than the image's runtime crashes at start (UnsupportedClassVersionError).
     * Compares the jars the Dockerfile copies with the Java version of its final FROM image.
     */
    static java.util.Optional<ValidationIssue> javaMismatch(Path context, Path dockerfile) {
        try {
            List<String> lines = Files.readAllLines(dockerfile);
            String image = null;
            List<String> jars = new ArrayList<>();
            for (String raw : lines) {
                String line = raw.trim();
                String upper = line.toUpperCase();
                if (upper.startsWith("FROM ")) {
                    image = line.split("\\s+")[1];
                    jars.clear(); // only the final stage matters
                } else if ((upper.startsWith("COPY ") || upper.startsWith("ADD ")) && !line.contains("--from")) {
                    List<String> args = java.util.Arrays.stream(line.split("\\s+")).skip(1).filter(a -> !a.startsWith("--")).toList();
                    args.subList(0, Math.max(0, args.size() - 1)).stream().filter(a -> a.endsWith(".jar")).forEach(jars::add);
                }
            }
            if (image == null || jars.isEmpty()) return java.util.Optional.empty();
            java.util.Optional<Integer> runtime = JavaVersions.fromImage(image);
            if (runtime.isEmpty()) return java.util.Optional.empty();
            for (String jar : jars) {
                for (Path file : resolve(context, jar)) {
                    java.util.Optional<Integer> needed = JavaVersions.fromJar(file);
                    if (needed.isPresent() && needed.get() > runtime.get()) {
                        return java.util.Optional.of(new ValidationIssue(Severity.ERROR, "body.dockerfile", null,
                                "The jar " + context.relativize(file) + " needs Java " + needed.get() + ", but the Dockerfile runs Java " + runtime.get()
                                        + " (" + image + ") - the container would crash on start",
                                "Set the project's javaVersion to " + JavaVersions.runtimeFor(needed.get()) + " (or leave it empty to detect it)"));
                    }
                }
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // the check is best effort; docker build reports real problems
        }
        return java.util.Optional.empty();
    }

    /** Files matching a COPY source (simple "*" wildcards in the file name only). */
    private static List<Path> resolve(Path context, String source) throws java.io.IOException {
        Path path = context.resolve(source).normalize();
        String name = path.getFileName().toString();
        if (!name.contains("*")) return Files.isRegularFile(path) ? List.of(path) : List.of();
        Path dir = path.getParent();
        if (dir == null || !Files.isDirectory(dir)) return List.of();
        java.nio.file.PathMatcher matcher = dir.getFileSystem().getPathMatcher("glob:" + name);
        try (var files = Files.list(dir)) {
            return files.filter(f -> matcher.matches(f.getFileName())).toList();
        }
    }

    private static Path dockerfile(Map<String, Object> b) {
        String file = string(b, "dockerfile").isEmpty() ? "Dockerfile" : string(b, "dockerfile");
        return Path.of(string(b, "context")).resolve(file).normalize();
    }

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Map<String, Object> b = step.body();
        String tag = string(b, "tag");
        List<String> args = new ArrayList<>(List.of("build", "--progress=plain", "-t", tag, "-f", dockerfile(b).toString()));
        map(b, "buildArgs").forEach((k, v) -> args.addAll(List.of("--build-arg", k + "=" + v)));
        if (!string(b, "platform").isEmpty()) args.addAll(List.of("--platform", string(b, "platform")));
        if (bool(b, "noCache")) args.add("--no-cache");
        if (bool(b, "pull")) args.add("--pull");
        args.add(string(b, "context"));
        try {
            ProcessRunner.Outcome outcome = docker.stream(args, Path.of(string(b, "context")), Map.of("BUILDKIT_PROGRESS", "plain"),
                    Duration.ofSeconds(integer(b, "timeoutSeconds", 1800)), context);
            StepRunResult failure = result(outcome, "docker build");
            if (failure != null) return failure;
            ProcessRunner.Captured inspect = docker.run(Duration.ofSeconds(15), "image", "inspect", "--format", "{{.Id}} {{.Size}}", tag);
            if (!inspect.ok()) {
                return StepRunResult.of(StepRunStatus.FAILED, 0, "Build finished but image " + tag + " was not found");
            }
            String[] parts = inspect.stdout().trim().split(" ");
            long size = parts.length > 1 ? Long.parseLong(parts[1]) : 0;
            context.log(ExecutionContext.SYSTEM, "Image " + tag + " built: " + parts[0] + " (" + (size / (1024 * 1024)) + " MB)");
            return StepRunResult.of(StepRunStatus.SUCCEEDED, 0, "Built " + tag);
        } catch (IOException e) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not start docker: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StepRunResult.of(StepRunStatus.CANCELLED, null, "Interrupted");
        }
    }
}
