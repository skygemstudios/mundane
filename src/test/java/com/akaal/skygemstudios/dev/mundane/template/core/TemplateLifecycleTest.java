package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.TestSupport;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.InputType;
import com.akaal.skygemstudios.dev.mundane.template.TemplateUsage;
import com.akaal.skygemstudios.dev.mundane.template.dto.CreateTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.ImportTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.SaveDraftRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateQuery;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateLifecycleTest {

    @TempDir
    Path dir;

    private static final List<InputDefinition> INPUTS =
            List.of(new InputDefinition("skipTests", InputType.BOOLEAN, true, false, null, null, null));

    @Test
    void draftPublishEditPublishDiffDeprecate() {
        TestSupport t = new TestSupport(dir);
        var service = t.templates;

        TemplateDefinition draft = service.createTemplate(new CreateTemplateRequest("maven-build", "command@1", "Build", "Build",
                INPUTS, TestSupport.body("./mvnw install -DskipTests={{skipTests}}"))).block();
        assertThat(draft.status()).isEqualTo(TemplateStatus.DRAFT);
        assertThat(draft.version()).isEqualTo(1);
        assertThat(dir.resolve("templates/maven-build/draft.yaml")).exists();

        TemplateDefinition v1 = service.publishDraft("maven-build").block();
        assertThat(v1.version()).isEqualTo(1);
        assertThat(v1.status()).isEqualTo(TemplateStatus.PUBLISHED);
        assertThat(dir.resolve("templates/maven-build/versions/1.yaml")).exists();
        assertThat(dir.resolve("templates/maven-build/draft.yaml")).doesNotExist();

        TemplateDefinition draft2 = service.createDraftFromVersion("maven-build", 1).block();
        assertThat(draft2.version()).isEqualTo(2);
        assertThatThrownBy(() -> service.createDraftFromVersion("maven-build", 1).block()).isInstanceOf(ResourceConflictException.class);

        service.saveDraft("maven-build", new SaveDraftRequest("command@1", "Build v2", "Build", INPUTS,
                TestSupport.body("./mvnw verify -DskipTests={{skipTests}}"))).block();
        assertThat(service.publishDraft("maven-build").block().version()).isEqualTo(2);

        // v1 is immutable
        assertThat(service.getVersion("maven-build", 1).block().body().get("script")).asString().contains("install");

        String diff = service.diff("maven-build", 1, 2).block().unifiedDiff();
        assertThat(diff).contains("-  script: \"./mvnw install").contains("+  script: \"./mvnw verify")
                .contains("-description: Build").doesNotContain("createdAt");

        assertThat(service.deprecateVersion("maven-build", 1).block().status()).isEqualTo(TemplateStatus.DEPRECATED);
        assertThat(service.listVersions("maven-build").collectList().block()).hasSize(2);
        assertThat(service.listTemplates(new TemplateQuery(null, null, "maven")).collectList().block())
                .singleElement().satisfies(s -> {
                    assertThat(s.latestVersion()).isEqualTo(2);
                    assertThat(s.hasDraft()).isFalse();
                });
    }

    @Test
    void invalidDraftCannotBePublished() {
        TestSupport t = new TestSupport(dir);
        t.templates.createTemplate(new CreateTemplateRequest("broken", "command@1", null, null, List.of(),
                TestSupport.body("echo {{missing}}"))).block();
        assertThatThrownBy(() -> t.templates.publishDraft("broken").block())
                .isInstanceOf(ResourceConflictException.class).hasMessageContaining("1 validation error");
    }

    @Test
    void duplicateNameIsAConflict() {
        TestSupport t = new TestSupport(dir);
        CreateTemplateRequest request = new CreateTemplateRequest("a", "command@1", null, null, List.of(), TestSupport.body("echo"));
        t.templates.createTemplate(request).block();
        assertThatThrownBy(() -> t.templates.createTemplate(request).block()).isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void previewRendersPlaceholdersAndChecksTheResult() throws Exception {
        TestSupport t = new TestSupport(dir);
        Path project = Files.createDirectories(dir.resolve("project"));
        t.templates.createTemplate(new CreateTemplateRequest("p", "command@1", null, null, INPUTS,
                TestSupport.body("echo {{#skipTests}}skipping{{/skipTests}} in {{vars.projectDir}}"))).block();

        var preview = t.templates.previewDraft("p", new PreviewRequest(Map.of("skipTests", "true"), Map.of("projectDir", project.toString()))).block();
        assertThat(preview.rendered().get("script")).isEqualTo("echo skipping in " + project);
        assertThat(preview.rendered().get("timeoutSeconds")).isEqualTo(600); // engine default applied
        assertThat(preview.validation().valid()).isTrue();

        var bad = t.templates.previewDraft("p", new PreviewRequest(Map.of("skipTests", "maybe"), Map.of())).block();
        assertThat(bad.validation().valid()).isFalse();
    }

    @Test
    void exportImportRoundTrip() {
        TestSupport t = new TestSupport(dir);
        t.templates.createTemplate(new CreateTemplateRequest("roundtrip", "command@1", "desc", "Build", INPUTS,
                TestSupport.body("echo {{skipTests}}"))).block();
        t.templates.publishDraft("roundtrip").block();
        String yaml = t.templates.exportVersion("roundtrip", 1).block();
        assertThat(yaml).contains("name: roundtrip").contains("engine: command@1");

        TemplateDefinition imported = t.templates.importTemplate(new ImportTemplateRequest(yaml.replace("roundtrip", "copied"))).block();
        assertThat(imported.name()).isEqualTo("copied");
        assertThat(imported.status()).isEqualTo(TemplateStatus.DRAFT);
        assertThat(imported.inputs()).isEqualTo(INPUTS);

        assertThatThrownBy(() -> t.templates.importTemplate(new ImportTemplateRequest("name: Bad Name\nengine: command@1\nbody: {}")).block())
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> t.templates.importTemplate(new ImportTemplateRequest(": : :")).block())
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void deleteIsBlockedWhenUsed() {
        TestSupport t = new TestSupport(dir);
        t.beans.addBean("usage", (TemplateUsage) name -> name.equals("used"));
        t.templates.createTemplate(new CreateTemplateRequest("used", "command@1", null, null, List.of(), TestSupport.body("echo"))).block();
        assertThatThrownBy(() -> t.templates.deleteTemplate("used").block()).isInstanceOf(ResourceConflictException.class);
        t.templates.createTemplate(new CreateTemplateRequest("free", "command@1", null, null, List.of(), TestSupport.body("echo"))).block();
        t.templates.deleteTemplate("free").block();
        assertThatThrownBy(() -> t.templates.getTemplate("free").block()).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void discardingTheOnlyDraftRemovesTheTemplate() {
        TestSupport t = new TestSupport(dir);
        t.templates.createTemplate(new CreateTemplateRequest("tmp", "command@1", null, null, List.of(), TestSupport.body("echo"))).block();
        t.templates.discardDraft("tmp").block();
        assertThat(t.templates.listTemplates(new TemplateQuery(null, null, null)).collectList().block()).isEmpty();
    }
}
