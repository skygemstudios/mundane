package com.akaal.skygemstudios.dev.mundane.engine.docker;

import com.akaal.skygemstudios.dev.mundane.detect.JavaVersionsTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DockerBuildJavaCheckTest {

    @TempDir
    Path context;

    @Test
    void jarNewerThanTheImageIsAnError() throws Exception {
        Files.createDirectories(context.resolve(".mundane/docker"));
        JavaVersionsTest.bootJar(context.resolve(".mundane/docker/app.jar"), 25);
        Path dockerfile = Files.writeString(context.resolve("Dockerfile"), "FROM eclipse-temurin:21-jre\nCOPY .mundane/docker/app.jar app.jar\n");
        assertThat(DockerBuildEngine.javaMismatch(context, dockerfile)).hasValueSatisfying(i -> {
            assertThat(i.message()).contains("needs Java 25").contains("runs Java 21");
            assertThat(i.hint()).contains("javaVersion to 25");
        });

        Files.writeString(dockerfile, "FROM eclipse-temurin:25-jre\nCOPY .mundane/docker/*.jar app.jar\n");
        assertThat(DockerBuildEngine.javaMismatch(context, dockerfile)).isEmpty();
    }

    @Test
    void onlyTheFinalStageCounts() throws Exception {
        JavaVersionsTest.bootJar(context.resolve("app.jar"), 25);
        Path dockerfile = Files.writeString(context.resolve("Dockerfile"),
                "FROM eclipse-temurin:21-jdk AS build\nCOPY app.jar /tmp/x.jar\nFROM eclipse-temurin:25-jre\nCOPY app.jar app.jar\n");
        assertThat(DockerBuildEngine.javaMismatch(context, dockerfile)).isEmpty();
    }
}
