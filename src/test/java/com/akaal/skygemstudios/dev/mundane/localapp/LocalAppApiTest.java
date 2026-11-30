package com.akaal.skygemstudios.dev.mundane.localapp;

import com.akaal.skygemstudios.dev.mundane.localapp.core.DefaultLocalAppServiceTestAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class LocalAppApiTest {

    @Autowired
    ApplicationContext context;

    private WebTestClient client() {
        return WebTestClient.bindToApplicationContext(context).configureClient().responseTimeout(Duration.ofSeconds(60)).build();
    }

    @Test
    void scanReturnsAList() {
        client().get().uri("/api/apps?all=true").exchange().expectStatus().isOk().expectBody().jsonPath("$").isArray();
    }

    @Test
    void stoppingIsValidatedAndMundaneNeverStopsItself() {
        client().post().uri("/api/apps/bogus/stop").exchange().expectStatus().isBadRequest();
        client().post().uri("/api/apps/pid-0/stop").exchange().expectStatus().isBadRequest();
        client().post().uri("/api/apps/pid-" + ProcessHandle.current().pid() + "/stop").exchange().expectStatus().isEqualTo(409);
        client().post().uri("/api/apps/pid-999999999/stop").exchange().expectStatus().isNotFound();
    }

    @Test
    void uptimeIsHumanReadable() {
        assertThat(DefaultLocalAppServiceTestAccess.uptime("00:42")).isEqualTo("42s");
        assertThat(DefaultLocalAppServiceTestAccess.uptime("05:03")).isEqualTo("5m");
        assertThat(DefaultLocalAppServiceTestAccess.uptime("12:34:56")).isEqualTo("12h 34m");
        assertThat(DefaultLocalAppServiceTestAccess.uptime("3-04:05:06")).isEqualTo("3d 4h");
    }
}
