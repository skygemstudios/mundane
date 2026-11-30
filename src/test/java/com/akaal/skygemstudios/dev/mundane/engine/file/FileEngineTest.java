package com.akaal.skygemstudios.dev.mundane.engine.file;

import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.format.FileFormat;
import com.akaal.skygemstudios.dev.mundane.format.FormatValidators;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FileEngineTest {

    @TempDir
    Path dir;

    private final FormatValidators validators = new FormatValidators(new DockerCli());
    private final FileEngine engine = new FileEngine(validators);

    private RenderedStep step(String file, String format, String content, Object... extra) {
        Map<String, Object> body = new LinkedHashMap<>(Map.of("path", dir.resolve(file).toString(), "format", format,
                "content", content, "overwrite", true, "backup", true));
        for (int i = 0; i < extra.length; i += 2) body.put((String) extra[i], extra[i + 1]);
        return new RenderedStep(FileEngine.ID, body);
    }

    private static final ExecutionContext NO_OP = new ExecutionContext() {
        public void log(String stream, String line) { }
        public boolean isCancelled() { return false; }
        public void onCancel(Runnable action) { }
    };

    @Test
    void writesTheFileAndKeepsABackup() throws Exception {
        Files.writeString(dir.resolve("app.yaml"), "old: true\n");
        var result = engine.execute(step("app.yaml", "yaml", "new: true"), NO_OP);
        assertThat(result.status()).isEqualTo(StepRunStatus.SUCCEEDED);
        assertThat(Files.readString(dir.resolve("app.yaml"))).isEqualTo("new: true\n");
        assertThat(Files.readString(dir.resolve("app.yaml.bak"))).isEqualTo("old: true\n");
    }

    @Test
    void refusesToOverwriteWhenDisabled() throws Exception {
        Files.writeString(dir.resolve("a.txt"), "x");
        assertThat(engine.validateRendered(step("a.txt", "text", "y", "overwrite", false)))
                .anySatisfy(i -> assertThat(i.message()).contains("overwrite is off"));
    }

    @Test
    void missingFolderAndRelativePathsAreErrors() {
        assertThat(engine.validateRendered(step("missing/Dockerfile", "text", "x"))).anySatisfy(i -> assertThat(i.field()).isEqualTo("body.path"));
        RenderedStep relative = new RenderedStep(FileEngine.ID, Map.of("path", "Dockerfile", "format", "text", "content", "x"));
        assertThat(engine.validateRendered(relative)).anySatisfy(i -> assertThat(i.message()).contains("absolute"));
    }

    @Test
    void invalidYamlAndJsonAreReportedWithLine() {
        List<ValidationIssue> yaml = validators.validate(FileFormat.YAML, "a: 1\nb: [1, 2\nc: 3\n", null);
        assertThat(yaml).singleElement().satisfies(i -> {
            assertThat(i.severity()).isEqualTo(Severity.ERROR);
            assertThat(i.line()).isNotNull();
        });
        assertThat(validators.validate(FileFormat.JSON, "{\"a\": }", null)).hasSize(1);
        assertThat(validators.validate(FileFormat.JSON, "{\"a\": 1}", null)).isEmpty();
    }

    @Test
    void dockerfileInstructionsAreChecked() {
        List<ValidationIssue> issues = validators.validate(FileFormat.DOCKERFILE, "FROM alpine\nRUNN echo hi\n", null);
        assertThat(issues).anySatisfy(i -> {
            assertThat(i.severity()).isEqualTo(Severity.ERROR);
            assertThat(i.line()).isEqualTo(2);
            assertThat(i.message()).contains("RUNN");
        });
        assertThat(validators.validate(FileFormat.DOCKERFILE, "COPY a b\n", null))
                .anySatisfy(i -> assertThat(i.message()).contains("start with FROM"));
    }

    @Test
    void absoluteCopySourcesAreRejected() {
        List<ValidationIssue> issues = validators.validate(FileFormat.DOCKERFILE,
                "FROM eclipse-temurin:21-jre\nCOPY /Users/me/app/target/app.jar app.jar\nCOPY --from=build /out/app.jar app.jar\n", null);
        assertThat(issues).filteredOn(i -> i.severity() == Severity.ERROR).singleElement()
                .satisfies(i -> {
                    assertThat(i.line()).isEqualTo(2);
                    assertThat(i.message()).contains("absolute path");
                });
    }

    @Test
    void nginxBracesAreChecked() {
        assertThat(validators.validate(FileFormat.NGINX, "server {\n  listen 80;\n", null))
                .anySatisfy(i -> assertThat(i.message()).contains("unclosed"));
    }
}
