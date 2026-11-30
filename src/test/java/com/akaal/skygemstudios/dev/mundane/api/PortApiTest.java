package com.akaal.skygemstudios.dev.mundane.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@SuppressWarnings("unchecked")
class PortApiTest {

    @Autowired
    ApplicationContext context;

    private WebTestClient client() {
        return WebTestClient.bindToApplicationContext(context).configureClient().responseTimeout(Duration.ofSeconds(60)).build();
    }

    @Test
    void reportsTakenPortsAndSuggestsFreeOnes() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            int busy = socket.getLocalPort();
            client().get().uri("/api/ports/" + busy).exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$.available").isEqualTo(false).jsonPath("$.usedBy").isNotEmpty();

            List<Map<String, Object>> free = client().get().uri("/api/ports/suggestions?near=" + busy + "&count=3").exchange()
                    .expectStatus().isOk().expectBodyList(Map.class).returnResult().getResponseBody().stream().map(m -> (Map<String, Object>) m).toList();
            assertThat(free).hasSize(3).allSatisfy(p -> assertThat(p).containsEntry("available", true));
            assertThat(free).extracting(p -> p.get("port")).doesNotContain(busy);
        }
    }

    @Test
    void validatesInput() {
        client().get().uri("/api/ports/0").exchange().expectStatus().isBadRequest();
        client().get().uri("/api/ports/abc").exchange().expectStatus().isBadRequest();
        client().get().uri("/api/ports/suggestions?count=50").exchange().expectStatus().isBadRequest();
        client().get().uri("/api/ports/suggestions?project=Not An Id").exchange().expectStatus().isBadRequest();
    }
}
