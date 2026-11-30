package com.akaal.skygemstudios.dev.mundane.api;

import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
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
class ProjectApiTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    MundaneProperties properties;

    @TempDir
    Path folder;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToApplicationContext(context).configureClient().responseTimeout(Duration.ofSeconds(60)).build();
    }

    private void template(String name, String script) {
        client.post().uri("/api/templates").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", name, "engine", "command@1",
                        "body", Map.of("workingDir", "{{vars.projectDir}}", "script", script)))
                .exchange().expectStatus().isCreated();
        client.post().uri("/api/templates/" + name + "/draft/publish").exchange().expectStatus().isCreated();
    }

    private void pipeline(String name, List<Map<String, Object>> variables, List<Map<String, Object>> steps) {
        client.post().uri("/api/pipelines").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", name, "variables", variables, "steps", steps))
                .exchange().expectStatus().isCreated();
    }

    private Map<String, Object> project(String id) {
        return client.get().uri("/api/projects/" + id).exchange().expectStatus().isOk().expectBody(Map.class).returnResult().getResponseBody();
    }

    private static List<String> variableNames(Map<String, Object> project) {
        return ((List<Map<String, Object>>) project.get("variables")).stream().map(v -> (String) v.get("name")).toList();
    }

    private static Map<String, Object> variable(Map<String, Object> project, String name) {
        return ((List<Map<String, Object>>) project.get("variables")).stream().filter(v -> v.get("name").equals(name)).findFirst().orElseThrow();
    }

    private static Map<String, Object> pipelineView(Map<String, Object> project, String id) {
        return ((List<Map<String, Object>>) project.get("pipelines")).stream().filter(v -> v.get("id").equals(id)).findFirst().orElseThrow();
    }

    private Map<String, Object> runAndWait(String uri) throws InterruptedException {
        String runId = client.post().uri(uri).exchange().expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        Map<String, Object> run = null;
        for (int i = 0; i < 100; i++) {
            run = client.get().uri("/api/runs/" + runId).exchange().expectBody(Map.class).returnResult().getResponseBody();
            if (!"RUNNING".equals(run.get("status"))) break;
            Thread.sleep(100);
        }
        return run;
    }

    @Test
    void aProjectCombinesTheVariablesOfItsPipelines() throws Exception {
        template("mp-write", "echo {{vars.greeting}} > {{vars.outFile}}");
        template("mp-port", "echo port {{vars.port}} > port.txt");
        // declared pipeline variables are ignored - only what the templates use counts
        pipeline("Write greeting",
                List.of(Map.of("name", "unusedVar", "defaultValue", "x", "required", false)),
                List.of(Map.of("name", "Write", "template", "mp-write", "version", "1")));
        pipeline("Write port", List.of(), List.of(Map.of("name", "Port", "template", "mp-port", "version", "1")));

        client.get().uri("/api/pipelines/write-greeting/variables").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$[*].name").value(n -> assertThat((List<Object>) n).containsExactlyInAnyOrder("projectDir", "greeting", "outFile"));

        client.post().uri("/api/projects").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Multi", "pipelineIds", List.of("write-greeting", "write-port"),
                        "variables", Map.of("projectDir", folder.toString(), "unrelated", "dropped")))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo("multi").jsonPath("$.ready").isEqualTo(false);

        Map<String, Object> p = project("multi");
        // union, each once - unusedVar / unrelated are not part of it
        assertThat(variableNames(p)).containsExactlyInAnyOrder("projectDir", "greeting", "outFile", "port");
        assertThat((List<String>) variable(p, "projectDir").get("usedBy")).containsExactly("Write greeting › Write", "Write port › Port");
        assertThat((List<String>) variable(p, "projectDir").get("pipelineIds")).containsExactly("write-greeting", "write-port");
        assertThat(variable(p, "greeting")).containsEntry("defaultValue", null).containsEntry("missing", true);
        assertThat((List<String>) pipelineView(p, "write-greeting").get("missingVariables")).containsExactlyInAnyOrder("greeting", "outFile");
        assertThat(pipelineView(p, "write-port")).containsEntry("ready", false).containsEntry("missingVariables", List.of("port"));

        // which pipeline to run must be clear
        client.post().uri("/api/projects/multi/runs").exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("pipeline");
        client.post().uri("/api/projects/multi/runs?pipeline=spring-run-local").exchange().expectStatus().isBadRequest();
        client.post().uri("/api/projects/multi/runs?pipeline=write-greeting").exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[*].field").value(f -> assertThat((List<Object>) f).contains("variables.outFile", "variables.greeting"));

        // dry run uses the project's values and executes nothing
        client.post().uri("/api/projects/multi/dry-run?pipeline=write-greeting").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.valid").isEqualTo(false)
                .jsonPath("$.pipeline.issues[*].field").value(f -> assertThat((List<Object>) f).contains("variables.outFile"));

        // give only one pipeline what it needs: it can run, the other still cannot
        client.put().uri("/api/projects/multi").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Multi", "pipelineIds", List.of("write-greeting", "write-port"),
                        "variables", Map.of("projectDir", folder.toString(), "outFile", "out.txt", "greeting", "hello")))
                .exchange().expectStatus().isOk();
        assertThat(pipelineView(project("multi"), "write-greeting")).containsEntry("ready", true);
        client.post().uri("/api/projects/multi/dry-run?pipeline=write-greeting").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.valid").isEqualTo(true).jsonPath("$.steps[0].rendered.script").isEqualTo("echo hello > out.txt");
        assertThat(folder.resolve("out.txt")).doesNotExist();
        Map<String, Object> run = runAndWait("/api/projects/multi/runs?pipeline=write-greeting");
        assertThat(run).containsEntry("status", "SUCCEEDED").containsEntry("projectId", "multi").containsEntry("pipelineId", "write-greeting");
        assertThat(Files.readString(folder.resolve("out.txt"))).isEqualTo("hello\n");
        client.post().uri("/api/projects/multi/runs?pipeline=write-port").exchange().expectStatus().isBadRequest();

        client.put().uri("/api/projects/multi").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Multi", "pipelineIds", List.of("write-greeting", "write-port"),
                        "variables", Map.of("projectDir", folder.toString(), "outFile", "out.txt", "port", "9000", "greeting", "hello")))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.ready").isEqualTo(true);
        assertThat(runAndWait("/api/projects/multi/runs?pipeline=write-port")).containsEntry("status", "SUCCEEDED");
        assertThat(Files.readString(folder.resolve("port.txt"))).isEqualTo("port 9000\n");

        Map<String, Object> after = project("multi");
        assertThat(pipelineView(after, "write-greeting")).containsEntry("lastRunStatus", "SUCCEEDED");
        assertThat(pipelineView(after, "write-port")).containsEntry("lastRunStatus", "SUCCEEDED");
        client.get().uri("/api/runs?project=multi").exchange().expectBody().jsonPath("$.length()").isEqualTo(2);

        // removing a pipeline drops the variables only it needed
        client.put().uri("/api/projects/multi").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Multi", "pipelineIds", List.of("write-port"),
                        "variables", Map.of("projectDir", folder.toString(), "outFile", "out.txt", "port", "9000")))
                .exchange().expectStatus().isOk();
        Map<String, Object> single = project("multi");
        assertThat(variableNames(single)).containsExactlyInAnyOrder("projectDir", "port");
        assertThat(runAndWait("/api/projects/multi/runs")).containsEntry("status", "SUCCEEDED"); // one pipeline: no ?pipeline needed

        // pipelines used by a project cannot be deleted
        client.delete().uri("/api/pipelines/write-port").exchange().expectStatus().isEqualTo(409);
        client.delete().uri("/api/pipelines/write-greeting").exchange().expectStatus().isNoContent();
    }

    @Test
    void legacySingleProjectFilesStillLoad() throws Exception {
        template("mp-legacy", "echo {{vars.thing}}");
        pipeline("Legacy pipeline", List.of(), List.of(Map.of("name", "Echo", "template", "mp-legacy", "version", "1")));
        Path file = properties.projectsDir().resolve("old-project.yaml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                id: old-project
                name: Old project
                pipelineId: legacy-pipeline
                variables: { thing: hi, projectDir: %s }
                createdAt: 2026-01-01T00:00:00Z
                updatedAt: 2026-01-01T00:00:00Z
                """.formatted(folder));
        Map<String, Object> p = project("old-project");
        assertThat(pipelineView(p, "legacy-pipeline")).containsEntry("ready", true);
        assertThat(variable(p, "thing")).containsEntry("value", "hi");
        assertThat(runAndWait("/api/projects/old-project/runs")).containsEntry("status", "SUCCEEDED");
    }

    @Test
    void javaVersionIsDetectedAndCanBeOverridden() throws Exception {
        template("mp-java", "echo java {{vars.javaVersion}} > java.txt");
        pipeline("Java version pipeline", List.of(), List.of(Map.of("name", "Echo", "template", "mp-java", "version", "1")));
        Files.writeString(folder.resolve("pom.xml"), "<project><properties><java.version>25</java.version></properties></project>");

        client.post().uri("/api/projects").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Detects java", "pipelineIds", List.of("java-version-pipeline"),
                        "variables", Map.of("projectDir", folder.toString())))
                .exchange().expectStatus().isCreated().expectBody().jsonPath("$.ready").isEqualTo(true);
        Map<String, Object> java = variable(project("detects-java"), "javaVersion");
        assertThat(java).containsEntry("value", null).containsEntry("defaultValue", "25").containsEntry("missing", false);
        assertThat((String) java.get("detectedFrom")).contains("pom.xml");

        assertThat(runAndWait("/api/projects/detects-java/runs")).containsEntry("status", "SUCCEEDED");
        assertThat(Files.readString(folder.resolve("java.txt"))).isEqualTo("java 25\n");

        // an explicit value overrides the detection
        client.put().uri("/api/projects/detects-java").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Detects java", "pipelineIds", List.of("java-version-pipeline"),
                        "variables", Map.of("projectDir", folder.toString(), "javaVersion", "21")))
                .exchange().expectStatus().isOk();
        assertThat(runAndWait("/api/projects/detects-java/runs")).containsEntry("status", "SUCCEEDED");
        assertThat(Files.readString(folder.resolve("java.txt"))).isEqualTo("java 21\n");

        client.post().uri("/api/detect").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("variables", List.of("javaVersion", "backendContainer"), "values", Map.of("backendDir", folder.toString())))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.javaVersion.value").isEqualTo("25")
                .jsonPath("$.backendContainer.value").isEqualTo(folder.getFileName().toString().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "") + "-backend");
    }

    @Test
    void requestsAreValidated() {
        client.post().uri("/api/projects").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", " ", "pipelineIds", List.of("Not An Id"), "variables", Map.of("bad name", "x")))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[*].field").value(f -> assertThat((List<Object>) f).contains("name", "pipelineIds[0]", "variables[bad name]"));
        client.post().uri("/api/projects").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "No pipelines", "pipelineIds", List.of()))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[0].field").isEqualTo("pipelineIds");
        client.post().uri("/api/projects").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "Ghost", "pipelineIds", List.of("spring-run-local", "spring-run-local", "no-such-pipeline")))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errors[*].field").value(f -> assertThat((List<Object>) f).containsExactly("pipelineIds[1]", "pipelineIds[2]"));
        client.get().uri("/api/projects/no-such-project").exchange().expectStatus().isNotFound();
    }
}
