package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.TestSupport;
import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.InputType;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TemplateValidatorTest {

    @TempDir
    Path dir;

    private ValidationReport validate(List<InputDefinition> inputs, Map<String, Object> body) {
        return new TestSupport(dir).validator.validate(new TemplateContent("command@1", inputs, body));
    }

    private static InputDefinition input(String name, InputType type, Object def) {
        return new InputDefinition(name, type, def, false, null, null, null);
    }

    @Test
    void validTemplatePasses() {
        ValidationReport report = validate(List.of(input("skipTests", InputType.BOOLEAN, true)),
                TestSupport.body("./mvnw clean install -DskipTests={{skipTests}}"));
        assertThat(report.valid()).isTrue();
        assertThat(report.issues()).isEmpty();
    }

    @Test
    void undeclaredPlaceholderIsAnErrorWithLine() {
        ValidationReport report = validate(List.of(), TestSupport.body("echo start\necho {{artifactId}}"));
        assertThat(report.valid()).isFalse();
        assertThat(report.issues()).anySatisfy(i -> {
            assertThat(i.severity()).isEqualTo(Severity.ERROR);
            assertThat(i.field()).isEqualTo("body.script");
            assertThat(i.line()).isEqualTo(2);
            assertThat(i.message()).contains("{{artifactId}}");
        });
    }

    @Test
    void pipelineVariablesAreAllowed() {
        assertThat(validate(List.of(), TestSupport.body("echo {{vars.appName}}")).valid()).isTrue();
    }

    @Test
    void unusedInputIsAWarning() {
        ValidationReport report = validate(List.of(input("unused", InputType.STRING, null)), TestSupport.body("echo hi"));
        assertThat(report.valid()).isTrue();
        assertThat(report.issues()).extracting(ValidationIssue::severity).containsExactly(Severity.WARNING);
    }

    @Test
    void unclosedSectionIsAnError() {
        ValidationReport report = validate(List.of(input("flag", InputType.BOOLEAN, true)), TestSupport.body("echo {{#flag}}on"));
        assertThat(report.valid()).isFalse();
        assertThat(report.issues()).anySatisfy(i -> assertThat(i.message()).startsWith("Template syntax error"));
    }

    @Test
    void bodyIsCheckedAgainstTheEngineSchema() {
        Map<String, Object> body = new LinkedHashMap<>(TestSupport.body("echo hi"));
        body.put("shell", "fish");
        body.put("timeoutSeconds", 0);
        body.put("unknown", true);
        ValidationReport report = validate(List.of(), body);
        assertThat(report.valid()).isFalse();
        assertThat(report.issues()).extracting(ValidationIssue::field)
                .contains("body.shell", "body.timeoutSeconds");
        assertThat(report.issues()).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void missingScriptIsReported() {
        ValidationReport report = validate(List.of(), Map.of("shell", "bash"));
        assertThat(report.issues()).anySatisfy(i -> assertThat(i.field()).isEqualTo("body.script"));
    }

    @Test
    void inputDefinitionsAreChecked() {
        ValidationReport report = validate(List.of(
                        input("port", InputType.PORT, 70000),
                        input("port", InputType.STRING, null),
                        new InputDefinition("kind", InputType.ENUM, null, false, null, null, List.of())),
                TestSupport.body("echo {{port}} {{kind}}"));
        assertThat(report.issues()).extracting(ValidationIssue::field)
                .contains("inputs[0].defaultValue", "inputs[1].name", "inputs[2].options");
    }

    @Test
    void dangerousCommandsAreWarnings() {
        ValidationReport report = validate(List.of(), TestSupport.body("sudo rm -rf /"));
        assertThat(report.valid()).isTrue();
        assertThat(report.issues()).filteredOn(i -> i.severity() == Severity.WARNING).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void unknownEngine() {
        ValidationReport report = new TestSupport(dir).validator.validate(new TemplateContent("nope@1", List.of(), Map.of()));
        assertThat(report.issues()).anySatisfy(i -> assertThat(i.field()).isEqualTo("engine"));
    }
}
