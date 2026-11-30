package com.akaal.skygemstudios.dev.mundane.engine.check;

import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.engine.spi.ExecutionContext;
import com.akaal.skygemstudios.dev.mundane.engine.spi.RenderedStep;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunStatus;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class CheckEngineTest {

    private HttpServer server;
    private final CheckEngine engine = new CheckEngine(new DockerCli());
    private final List<String> lines = new CopyOnWriteArrayList<>();
    private final ExecutionContext context = new ExecutionContext() {
        public void log(String stream, String line) { lines.add(line); }
        public boolean isCancelled() { return false; }
        public void onCancel(Runnable action) { }
    };

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", ex -> { ex.sendResponseHeaders(200, -1); ex.close(); });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private RenderedStep http(String path, String expected, Object retries) {
        return new RenderedStep(CheckEngine.ID, Map.of("kind", "http", "url", "http://127.0.0.1:" + server.getAddress().getPort() + path,
                "expectedStatus", expected, "retries", retries, "delaySeconds", 0, "requestTimeoutSeconds", 2));
    }

    @Test
    void passesWhenTheStatusMatches() {
        assertThat(engine.execute(http("/ok", "200", 3), context).status()).isEqualTo(StepRunStatus.SUCCEEDED);
        assertThat(lines).first().asString().contains("HTTP 200");
    }

    @Test
    void anyAcceptsEveryAnswerAndListsAreSupported() {
        assertThat(engine.execute(http("/missing", "any", 1), context).status()).isEqualTo(StepRunStatus.SUCCEEDED);
        assertThat(engine.execute(http("/missing", "200,404", 1), context).status()).isEqualTo(StepRunStatus.SUCCEEDED);
    }

    @Test
    void failsAfterTheGivenAttempts() {
        var result = engine.execute(http("/missing", "200", "2"), context);
        assertThat(result.status()).isEqualTo(StepRunStatus.FAILED);
        assertThat(lines).hasSize(2);
    }

    @Test
    void renderedValuesAreChecked() {
        assertThat(engine.validateRendered(http("/ok", "abc", 1))).anySatisfy(i -> assertThat(i.field()).isEqualTo("body.expectedStatus"));
        assertThat(engine.validateRendered(http("/ok", "200", "lots"))).anySatisfy(i -> assertThat(i.field()).isEqualTo("body.retries"));
        assertThat(engine.validateRendered(new RenderedStep(CheckEngine.ID, Map.of("kind", "http", "url", "not a url", "retries", 1, "delaySeconds", 0))))
                .anySatisfy(i -> assertThat(i.field()).isEqualTo("body.url"));
    }
}
