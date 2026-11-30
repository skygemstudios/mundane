package com.akaal.skygemstudios.dev.mundane.api;

import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunDetail;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@SuppressWarnings("unchecked")
class ApiIntegrationTest {

    @Autowired
    ApplicationContext context;

    @TempDir
    Path project;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToApplicationContext(context).configureClient().responseTimeout(Duration.ofSeconds(30)).build();
    }

    @Test
    void builtInTemplatesAreInstalled() {
        client.get().uri("/api/templates").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$[*].name").value(names -> assertThat((List<Object>) names).contains("maven-build", "gradle-build", "npm-build"));
    }

    @Test
    void invalidRequestsAreRejectedWithFieldErrors() {
        client.post().uri("/api/templates").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Bad Name", "engine", "command", "body", Map.of()))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[*].field").value(fields -> assertThat((List<Object>) fields).contains("name", "engine"));

        client.get().uri("/api/templates/maven-build/versions/abc").exchange().expectStatus().isBadRequest();
        client.get().uri("/api/templates/does-not-exist").exchange().expectStatus().isNotFound();
        client.get().uri("/api/engines/command@1").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.bodySchema.required[0]").isEqualTo("script");
    }

    @Test
    void createPublishAndRunATemplate() throws Exception {
        client.post().uri("/api/templates").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "say-hello", "engine", "command@1",
                        "inputs", List.of(Map.of("name", "who", "type", "STRING", "defaultValue", "world", "required", true)),
                        "body", Map.of("workingDir", "{{vars.projectDir}}", "script", "echo hello {{who}}\npwd")))
                .exchange().expectStatus().isCreated();

        client.post().uri("/api/templates/say-hello/draft/publish").exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.version").isEqualTo(1);

        // missing working dir -> 400 before anything runs
        client.post().uri("/api/step-runs").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("templateName", "say-hello", "version", "1", "vars", Map.of()))
                .exchange().expectStatus().isBadRequest();

        String id = client.post().uri("/api/step-runs").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("templateName", "say-hello", "version", "1", "inputs", Map.of("who", "mundane"),
                        "vars", Map.of("projectDir", project.toString())))
                .exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        StepRunDetail detail = null;
        for (int i = 0; i < 100; i++) {
            detail = client.get().uri("/api/step-runs/" + id).exchange().expectBody(StepRunDetail.class).returnResult().getResponseBody();
            if (detail.status() != StepRunStatus.RUNNING) break;
            Thread.sleep(100);
        }
        assertThat(detail.status()).isEqualTo(StepRunStatus.SUCCEEDED);
        assertThat(detail.rendered().get("script")).isEqualTo("echo hello mundane\npwd");

        String log = client.get().uri("/api/step-runs/" + id + "/log").exchange()
                .expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
        assertThat(log).contains("hello mundane").contains(project.getFileName().toString());
    }
}
