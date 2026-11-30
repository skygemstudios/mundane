package com.akaal.skygemstudios.dev.mundane.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@SuppressWarnings("unchecked")
class PipelineApiTest {

    @Autowired
    ApplicationContext context;

    @TempDir
    Path project;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToApplicationContext(context).configureClient().responseTimeout(Duration.ofSeconds(60)).build();
    }

    private void publishTemplate(String name, String script) {
        client.post().uri("/api/templates").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", name, "engine", "command@1",
                        "inputs", List.of(Map.of("name", "text", "type", "STRING", "defaultValue", "default", "required", false)),
                        "body", Map.of("workingDir", "{{vars.projectDir}}", "script", script)))
                .exchange().expectStatus().isCreated();
        client.post().uri("/api/templates/" + name + "/draft/publish").exchange().expectStatus().isCreated();
    }

    private Map<String, Object> waitForRun(String id) throws InterruptedException {
        Map<String, Object> run = null;
        for (int i = 0; i < 200; i++) {
            run = client.get().uri("/api/runs/" + id).exchange().expectStatus().isOk().expectBody(Map.class).returnResult().getResponseBody();
            if (!"RUNNING".equals(run.get("status"))) return run;
            Thread.sleep(100);
        }
        return run;
    }

    private String start(String pipeline, Map<String, Object> vars) {
        return client.post().uri("/api/pipelines/" + pipeline + "/runs").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("variables", vars)).exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    @Test
    void builtInPipelinesAreInstalled() {
        client.get().uri("/api/pipelines").exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$[*].id").value(ids ->
                        assertThat((List<Object>) ids).contains("spring-to-docker", "react-to-docker", "full-stack-compose", "spring-run-local"))
                .jsonPath("$[*].name").value(names -> assertThat((List<Object>) names).contains("Spring Boot → Docker"));
        client.post().uri("/api/pipelines/spring-run-local/validate").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.valid").isEqualTo(true);
        client.post().uri("/api/pipelines/spring-to-docker/validate").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.valid").isEqualTo(true);
    }

    @Test
    void createValidateDryRunRunAndRerun() throws Exception {
        publishTemplate("p-write", "echo {{text}} > out.txt\necho wrote {{vars.greeting}}");
        publishTemplate("p-read", "cat out.txt");
        publishTemplate("p-fail", "echo about to fail\nexit 3");

        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Demo pipeline", "description", "test",
                        "steps", List.of(
                                Map.of("name", "Write", "template", "p-write", "version", "1", "inputs", Map.of("text", "{{vars.greeting}} there")),
                                Map.of("name", "Read", "template", "p-read", "version", "1"))))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo("demo-pipeline").jsonPath("$.name").isEqualTo("Demo pipeline");

        client.post().uri("/api/pipelines/demo-pipeline/validate").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.valid").isEqualTo(true)
                .jsonPath("$.issues[0].message").value(m -> assertThat(m.toString()).contains("projectDir").contains("greeting"));
        client.get().uri("/api/pipelines/demo-pipeline").exchange().expectBody().jsonPath("$.variables.length()").isEqualTo(0);

        client.post().uri("/api/pipelines/demo-pipeline/dry-run").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("variables", Map.of("projectDir", project.toString(), "greeting", "hi")))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.valid").isEqualTo(true)
                .jsonPath("$.steps[0].rendered.script").isEqualTo("echo hi there > out.txt\necho wrote hi");
        assertThat(project.resolve("out.txt")).doesNotExist(); // dry run executes nothing

        // missing required variable
        client.post().uri("/api/pipelines/demo-pipeline/runs").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("variables", Map.of())).exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[*].field").value(f -> assertThat((List<Object>) f).containsExactlyInAnyOrder("variables.projectDir", "variables.greeting"));

        String id = start("demo-pipeline", Map.of("projectDir", project.toString(), "greeting", "hi"));
        Map<String, Object> run = waitForRun(id);
        assertThat(run.get("status")).isEqualTo("SUCCEEDED");
        assertThat(Files.readString(project.resolve("out.txt"))).isEqualTo("hi there\n");
        String log = client.get().uri("/api/runs/" + id + "/steps/1/log").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(log).contains("hi there");

        // add a failing step in the middle: later steps are skipped
        client.put().uri("/api/pipelines/demo-pipeline").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Demo pipeline – with a failing step", "description", "test",
                        "steps", List.of(
                                Map.of("name", "Write", "template", "p-write", "version", "1"),
                                Map.of("name", "Fail", "template", "p-fail", "version", "1"),
                                Map.of("name", "Read", "template", "p-read", "version", "1"))))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo("demo-pipeline").jsonPath("$.name").isEqualTo("Demo pipeline – with a failing step");
        String failedId = start("demo-pipeline", Map.of("projectDir", project.toString(), "greeting", "hi"));
        Map<String, Object> failed = waitForRun(failedId);
        assertThat(failed.get("status")).isEqualTo("FAILED");
        assertThat(failed.get("pipelineId")).isEqualTo("demo-pipeline");
        assertThat(failed.get("pipelineName")).isEqualTo("Demo pipeline – with a failing step");
        List<Map<String, Object>> steps = (List<Map<String, Object>>) failed.get("steps");
        assertThat(steps).extracting(s -> s.get("status")).containsExactly("SUCCEEDED", "FAILED", "SKIPPED");
        assertThat(steps.get(1).get("exitCode")).isEqualTo(3);

        // re-run from the failed step: step 0 is reused (skipped)
        String rerunId = client.post().uri("/api/runs/" + failedId + "/rerun").exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        Map<String, Object> rerun = waitForRun(rerunId);
        assertThat(rerun.get("rerunOf")).isEqualTo(failedId);
        assertThat((List<Map<String, Object>>) rerun.get("steps")).extracting(s -> s.get("status")).containsExactly("SKIPPED", "FAILED", "SKIPPED");

        client.get().uri("/api/runs?pipeline=demo-pipeline").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(3);
        client.get().uri("/api/runs?status=bogus").exchange().expectStatus().isBadRequest();

        // a template used by a pipeline cannot be deleted
        client.delete().uri("/api/templates/p-read").exchange().expectStatus().isEqualTo(409);

        client.delete().uri("/api/runs/" + rerunId).exchange().expectStatus().isNoContent();
        client.get().uri("/api/runs/" + rerunId).exchange().expectStatus().isNotFound();

        // delete several at once; unknown ids are reported, not fatal
        client.post().uri("/api/runs/delete").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("ids", List.of(id, failedId, rerunId)))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.deleted.length()").isEqualTo(2)
                .jsonPath("$.skipped[0].id").isEqualTo(rerunId)
                .jsonPath("$.skipped[0].reason").isEqualTo("not found");
        client.get().uri("/api/runs?pipeline=demo-pipeline").exchange().expectBody().jsonPath("$.length()").isEqualTo(0);
        client.post().uri("/api/runs/delete").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("ids", List.of("not-a-uuid"))).exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("ids[0]");
        client.post().uri("/api/runs/delete").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("ids", List.of())).exchange().expectStatus().isBadRequest();
    }

    @Test
    void validationFindsBrokenReferences() {
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "broken-pipeline",
                        "steps", List.of(
                                Map.of("name", "Missing", "template", "no-such-template", "version", "1"),
                                Map.of("name", "Fine", "template", "maven-build", "version", "1"),
                                Map.of("name", "Bad version", "template", "maven-build", "version", "99"))))
                .exchange().expectStatus().isCreated();
        client.post().uri("/api/pipelines/broken-pipeline/validate").exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.valid").isEqualTo(false)
                .jsonPath("$.issues[*].field").value(fields ->
                        assertThat((List<Object>) fields).contains("steps[0].template", "steps[2].version"));

        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "   ", "steps", List.of(Map.of("name", "", "template", "X", "version", "v1"))))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[*].field").value(fields ->
                        assertThat((List<Object>) fields).contains("name", "steps[0].name", "steps[0].template", "steps[0].version"));
    }

    @Test
    void namesAreFreeTextAndIdsAreDerived() {
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Orders API → Docker (prod)", "steps", List.of()))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo("orders-api-docker-prod");
        // same name (any case) is a conflict, a similar name gets a suffixed id
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "orders api → docker (PROD)", "steps", List.of()))
                .exchange().expectStatus().isEqualTo(409);
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Orders API: Docker, prod", "steps", List.of()))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo("orders-api-docker-prod-2");
        client.post().uri("/api/pipelines/orders-api-docker-prod/duplicate").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("newName", "Café déploiement")).exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo("cafe-deploiement");
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "bad\u0007name", "steps", List.of())).exchange().expectStatus().isBadRequest();
        client.get().uri("/api/pipelines/Not An Id").exchange().expectStatus().isBadRequest();
    }

    @Test
    void javaServiceTemplatesAreTested() throws Exception {
        for (String template : List.of("java-service-start", "java-service-stop")) {
            String id = client.post().uri("/api/templates/" + template + "/versions/1/tests/run").exchange().expectStatus().isAccepted()
                    .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
            Map<String, Object> run = null;
            for (int i = 0; i < 100; i++) {
                run = client.get().uri("/api/test-runs/" + id).exchange().expectBody(Map.class).returnResult().getResponseBody();
                if (!"RUNNING".equals(run.get("status"))) break;
                Thread.sleep(100);
            }
            assertThat(run.get("status")).as(template + " " + run).isEqualTo("PASSED");
        }
    }

    @Test
    void templateTestsRunInASandboxAndVerifyTheVersion() throws Exception {
        client.get().uri("/api/templates/dockerignore/tests").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(2);
        String id = client.post().uri("/api/templates/dockerignore/versions/1/tests/run").exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        Map<String, Object> run = null;
        for (int i = 0; i < 100; i++) {
            run = client.get().uri("/api/test-runs/" + id).exchange().expectBody(Map.class).returnResult().getResponseBody();
            if (!"RUNNING".equals(run.get("status"))) break;
            Thread.sleep(100);
        }
        assertThat(run.get("status")).isEqualTo("PASSED");
        client.get().uri("/api/templates/dockerignore").exchange().expectBody().jsonPath("$.versions[0].verified").isEqualTo(true);

        // a failing expectation is reported
        client.put().uri("/api/templates/dockerignore/tests").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("tests", List.of(Map.of("name", "wrong", "expect", Map.of("fileContains", Map.of(".dockerignore", "not-there"))))))
                .exchange().expectStatus().isOk();
        String failing = client.post().uri("/api/templates/dockerignore/versions/1/tests/run").exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        for (int i = 0; i < 100; i++) {
            run = client.get().uri("/api/test-runs/" + failing).exchange().expectBody(Map.class).returnResult().getResponseBody();
            if (!"RUNNING".equals(run.get("status"))) break;
            Thread.sleep(100);
        }
        assertThat(run.get("status")).isEqualTo("FAILED");
        assertThat(((List<Map<String, Object>>) run.get("results")).getFirst().get("failures").toString()).contains("not-there");

        client.put().uri("/api/templates/dockerignore/tests").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("tests", List.of(Map.of("name", "")))).exchange().expectStatus().isBadRequest();
    }

    @Test
    void engineAndValidatorCatalogue() {
        client.get().uri("/api/engines").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$[*].id").value(ids -> assertThat((List<Object>) ids)
                        .containsExactlyInAnyOrder("check@1", "command@1", "compose@1", "docker-build@1", "docker-run@1", "file@1"));
        client.get().uri("/api/validators").exchange().expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(8);
        client.get().uri("/api/docker/ports/0/available").exchange().expectStatus().isBadRequest();
        client.get().uri("/api/docker/ports/abc/available").exchange().expectStatus().isBadRequest();
        client.post().uri("/api/docker/containers/bad name!/start").exchange().expectStatus().isBadRequest();
        client.get().uri("/api/docker/containers/mundane-no-such-container-xyz").exchange().expectStatus().isNotFound();
    }
}
