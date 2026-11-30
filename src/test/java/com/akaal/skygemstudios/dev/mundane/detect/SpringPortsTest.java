package com.akaal.skygemstudios.dev.mundane.detect;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class SpringPortsTest {

    @TempDir
    Path dir;

    @Test
    void readsNestedYaml() throws Exception {
        Path res = Files.createDirectories(dir.resolve("src/main/resources"));
        Files.writeString(res.resolve("application.yaml"), """
                spring:
                  application:
                    name: demo
                server:
                  port: 7070   # local only
                  address: 127.0.0.1
                management:
                  server:
                    port: 9999
                """);
        assertThat(SpringPorts.detect(dir)).hasValueSatisfying(d -> {
            assertThat(d.port()).isEqualTo(7070);
            assertThat(d.source()).isEqualTo("src/main/resources/application.yaml");
        });
    }

    @Test
    void readsPropertiesAndPlaceholders() throws Exception {
        Path res = Files.createDirectories(dir.resolve("src/main/resources"));
        Files.writeString(res.resolve("application.properties"), "spring.application.name=demo\nserver.port=${PORT:9090}\n");
        assertThat(SpringPorts.detect(dir)).hasValueSatisfying(d -> assertThat(d.port()).isEqualTo(9090));
    }

    @Test
    void ignoresOtherPortsAndFallsBackToSpringsDefault() throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<project/>");
        Path res = Files.createDirectories(dir.resolve("src/main/resources"));
        Files.writeString(res.resolve("application.yml"), "management:\n  server:\n    port: 9999\n");
        assertThat(SpringPorts.detect(dir)).hasValueSatisfying(d -> {
            assertThat(d.port()).isEqualTo(8080);
            assertThat(d.source()).contains("default");
        });
        assertThat(SpringPorts.detect(dir.resolve("missing"))).isEmpty();
    }

    @Test
    void flatYamlKeys() {
        assertThat(SpringPorts.fromYaml("server.port: 8181\n")).contains(8181);
        assertThat(SpringPorts.fromYaml("server:\n  port: '8282'\n")).contains(8282);
    }
}
