package com.akaal.skygemstudios.dev.mundane.detect;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.assertj.core.api.Assertions.assertThat;

public class JavaVersionsTest {

    @TempDir
    Path dir;

    /** A Spring Boot style jar whose Start-Class was compiled for the given Java version. */
    public static Path bootJar(Path file, int javaVersion) throws Exception {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Start-Class", "demo.App");
        try (OutputStream out = Files.newOutputStream(file); JarOutputStream jar = new JarOutputStream(out, manifest)) {
            jar.putNextEntry(new JarEntry("BOOT-INF/classes/demo/App.class"));
            int major = javaVersion + 44;
            jar.write(new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, (byte) (major >> 8), (byte) major});
            jar.closeEntry();
        }
        return file;
    }

    @Test
    void readsMavenProperties() throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<project><properties><java.version>25</java.version></properties></project>");
        assertThat(JavaVersions.detect(dir)).hasValueSatisfying(d -> {
            assertThat(d.javaVersion()).isEqualTo(25);
            assertThat(d.runtime()).isEqualTo(25);
            assertThat(d.source()).isEqualTo("pom.xml");
        });
    }

    @Test
    void compilerReleaseWinsAndOldVersionsRunOnTheOldestImage() throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<properties><maven.compiler.release>1.8</maven.compiler.release></properties>");
        assertThat(JavaVersions.detect(dir)).hasValueSatisfying(d -> {
            assertThat(d.javaVersion()).isEqualTo(8);
            assertThat(d.runtime()).isEqualTo(17);
        });
    }

    @Test
    void readsGradleToolchains() throws Exception {
        Files.writeString(dir.resolve("build.gradle.kts"), "java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }");
        assertThat(JavaVersions.detect(dir)).hasValueSatisfying(d -> assertThat(d.javaVersion()).isEqualTo(21));
        Files.delete(dir.resolve("build.gradle.kts"));
        Files.writeString(dir.resolve("build.gradle"), "sourceCompatibility = JavaVersion.VERSION_17");
        assertThat(JavaVersions.detect(dir)).hasValueSatisfying(d -> assertThat(d.javaVersion()).isEqualTo(17));
    }

    @Test
    void fallsBackToTheBuiltJar() throws Exception {
        Files.createDirectories(dir.resolve("target"));
        bootJar(dir.resolve("target/app.jar"), 23);
        assertThat(JavaVersions.detect(dir)).hasValueSatisfying(d -> {
            assertThat(d.javaVersion()).isEqualTo(23);
            assertThat(d.runtime()).isEqualTo(25);
            assertThat(d.source()).contains("target/app.jar");
        });
        assertThat(JavaVersions.detect(dir.resolve("missing"))).isEmpty();
    }

    @Test
    void readsImageVersions() {
        assertThat(JavaVersions.fromImage("eclipse-temurin:21-jre")).contains(21);
        assertThat(JavaVersions.fromImage("amazoncorretto:17")).contains(17);
        assertThat(JavaVersions.fromImage("nginx:1.27-alpine")).isEmpty();
    }
}
