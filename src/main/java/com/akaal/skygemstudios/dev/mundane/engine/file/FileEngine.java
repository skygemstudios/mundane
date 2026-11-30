package com.akaal.skygemstudios.dev.mundane.engine.file;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.engine.spi.StepRunResult;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import com.akaal.skygemstudios.dev.mundane.format.FileFormat;
import com.akaal.skygemstudios.dev.mundane.format.FormatValidators;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code file@1}: writes a file (Dockerfile, nginx.conf, docker-compose.yml...) from a template.
 */
@Component
public class FileEngine implements TemplateEngine {

    public static final String ID = "file@1";

    private final FormatValidators validators;
    private final EngineDescriptor descriptor;

    public FileEngine(FormatValidators validators) {
        this.validators = validators;
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("path", Map.of("type", "string", "title", "Output file", "minLength", 1,
                "default", "{{vars.projectDir}}/Dockerfile", "description", "Absolute path of the file to write"));
        properties.put("format", Map.of("type", "string", "title", "Format", "enum", FileFormat.ids(), "default", "text",
                "description", "Decides which syntax check runs before the file is written"));
        properties.put("content", Map.of("type", "string", "title", "Content", "minLength", 1,
                "description", "File content. Use {{input}}, {{vars.name}} and {{#flag}}...{{/flag}} sections."));
        properties.put("overwrite", Map.of("type", "boolean", "title", "Overwrite an existing file", "default", true));
        properties.put("backup", Map.of("type", "boolean", "title", "Keep a .bak copy of the existing file", "default", true));
        this.descriptor = new EngineDescriptor(ID, "File", 1,
                "Writes a file (Dockerfile, nginx.conf, docker-compose.yml...) from a template, after checking its syntax.",
                Map.of("type", "object", "required", List.of("path", "content"), "additionalProperties", false, "properties", properties),
                Map.of("ui:order", List.of("path", "format", "content", "overwrite", "backup"),
                        "content", Map.of("ui:widget", "code", "ui:languageFrom", "format",
                                "ui:languages", Map.of("dockerfile", "dockerfile", "compose", "yaml", "yaml", "yaml", "json", "json", "properties", "ini"))),
                """
                        ## File

                        Renders the content and writes it to *Output file*.

                        ### Checks before writing
                        | Format | Check |
                        |---|---|
                        | dockerfile | known instructions, starts with FROM, then `docker build --check` |
                        | compose | YAML syntax, then `docker compose config` |
                        | yaml / json | parse |
                        | nginx | brace balance, then `nginx -t` (when `nginx:alpine` is pulled) |

                        Docker-based checks run only when Docker is running; otherwise the built-in ones still do.

                        ### Behaviour
                        - The folder of the file must already exist.
                        - With *Overwrite* off, the step fails when the file exists.
                        - With *Backup* on, the previous file is kept as `<file>.bak`.

                        ### Example
                        ```dockerfile
                        FROM eclipse-temurin:{{javaVersion}}-jre
                        COPY target/*.jar app.jar
                        ENTRYPOINT ["java", "-jar", "app.jar"]
                        ```
                        """,
                """
                        name: spring-dockerfile
                        engine: file@1
                        inputs:
                          - name: javaVersion
                            type: ENUM
                            options: ["17", "21", "25"]
                            defaultValue: "21"
                        body:
                          path: "{{vars.projectDir}}/Dockerfile"
                          format: dockerfile
                          content: |
                            FROM eclipse-temurin:{{javaVersion}}-jre
                            WORKDIR /app
                            COPY target/*.jar app.jar
                            ENTRYPOINT ["java", "-jar", "app.jar"]
                        """,
                "The file was written and its syntax check had no errors");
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
        String path = String.valueOf(step.body().getOrDefault("path", "")).trim();
        Path target = null;
        if (path.isEmpty()) {
            issues.add(issue(Severity.ERROR, "body.path", "Output file is empty", "Set vars.projectDir or an explicit path"));
        } else if (!Path.of(path).isAbsolute()) {
            issues.add(issue(Severity.ERROR, "body.path", "Output file must be an absolute path: " + path, null));
        } else {
            target = Path.of(path);
            if (target.getParent() == null || !Files.isDirectory(target.getParent())) {
                issues.add(issue(Severity.ERROR, "body.path", "Folder does not exist: " + target.getParent(), null));
            } else if (Files.isDirectory(target)) {
                issues.add(issue(Severity.ERROR, "body.path", "Output file is a directory: " + target, null));
            } else if (Files.exists(target) && !Boolean.TRUE.equals(step.body().get("overwrite"))) {
                issues.add(issue(Severity.ERROR, "body.path", "File already exists and overwrite is off: " + target, null));
            }
        }
        FileFormat format = FileFormat.from(step.body().get("format"));
        issues.addAll(validators.validate(format, String.valueOf(step.body().getOrDefault("content", "")), target));
        return issues;
    }

    @Override
    public StepRunResult execute(RenderedStep step, ExecutionContext context) {
        Path target = Path.of(String.valueOf(step.body().get("path")).trim());
        String content = String.valueOf(step.body().getOrDefault("content", ""));
        if (!content.endsWith("\n")) content += "\n";
        try {
            if (Files.exists(target) && Boolean.TRUE.equals(step.body().get("backup"))) {
                Path backup = target.resolveSibling(target.getFileName() + ".bak");
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
                context.log(ExecutionContext.SYSTEM, "Backed up existing file to " + backup);
            }
            Files.writeString(target, content);
            long lines = content.lines().count();
            context.log(ExecutionContext.SYSTEM, "Wrote " + target + " (" + lines + " lines)");
            content.lines().forEach(l -> context.log(ExecutionContext.STDOUT, l));
            return StepRunResult.of(StepRunStatus.SUCCEEDED, null, "Wrote " + target.getFileName());
        } catch (IOException e) {
            return StepRunResult.of(StepRunStatus.FAILED, null, "Could not write " + target + ": " + e.getMessage());
        }
    }

    private static ValidationIssue issue(Severity severity, String field, String message, String hint) {
        return new ValidationIssue(severity, field, null, message, hint);
    }
}
