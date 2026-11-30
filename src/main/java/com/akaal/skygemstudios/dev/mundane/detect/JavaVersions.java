package com.akaal.skygemstudios.dev.mundane.detect;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Works out which Java version a project is built for, and which runtime image can run it.
 */
public final class JavaVersions {

    /** Java runtime images offered by the Dockerfile templates (LTS releases). */
    public static final List<Integer> RUNTIMES = List.of(17, 21, 25);

    private static final List<Pattern> POM = List.of(
            Pattern.compile("<maven\\.compiler\\.release>\\s*([0-9.]+)\\s*</"),
            Pattern.compile("<java\\.version>\\s*([0-9.]+)\\s*</"),
            Pattern.compile("<maven\\.compiler\\.target>\\s*([0-9.]+)\\s*</"),
            Pattern.compile("<release>\\s*([0-9.]+)\\s*</release>"),
            Pattern.compile("<target>\\s*([0-9.]+)\\s*</target>"));
    private static final List<Pattern> GRADLE = List.of(
            Pattern.compile("JavaLanguageVersion\\.of\\(\\s*([0-9]+)\\s*\\)"),
            Pattern.compile("(?:sourceCompatibility|targetCompatibility)\\s*=?\\s*JavaVersion\\.VERSION_([0-9_]+)"),
            Pattern.compile("(?:sourceCompatibility|targetCompatibility)\\s*=?\\s*['\"]?([0-9.]+)['\"]?"),
            Pattern.compile("jvmToolchain\\(\\s*([0-9]+)\\s*\\)"));

    private JavaVersions() {
    }

    /** A detected Java version and where it came from. */
    public record Detection(int javaVersion, String source) {

        /** Smallest runtime image that can run this version. */
        public int runtime() {
            return runtimeFor(javaVersion);
        }
    }

    public static int runtimeFor(int javaVersion) {
        return RUNTIMES.stream().filter(r -> r >= javaVersion).findFirst().orElse(RUNTIMES.getLast());
    }

    /** pom.xml, then Gradle build files, then a built jar. */
    public static Optional<Detection> detect(Path projectDir) {
        if (projectDir == null || !Files.isDirectory(projectDir)) return Optional.empty();
        return fromFile(projectDir.resolve("pom.xml"), POM, "pom.xml")
                .or(() -> fromFile(projectDir.resolve("build.gradle.kts"), GRADLE, "build.gradle.kts"))
                .or(() -> fromFile(projectDir.resolve("build.gradle"), GRADLE, "build.gradle"))
                .or(() -> newestJar(projectDir).flatMap(jar -> fromJar(jar)
                        .map(v -> new Detection(v, "the built jar " + projectDir.relativize(jar)))));
    }

    private static Optional<Detection> fromFile(Path file, List<Pattern> patterns, String label) {
        if (!Files.isRegularFile(file)) return Optional.empty();
        try {
            String text = Files.readString(file);
            for (Pattern p : patterns) {
                Matcher m = p.matcher(text);
                if (m.find()) {
                    Optional<Integer> v = parse(m.group(1));
                    if (v.isPresent()) return Optional.of(new Detection(v.get(), label));
                }
            }
        } catch (IOException ignored) {
            // unreadable build file
        }
        return Optional.empty();
    }

    /** "1.8" -> 8, "17" -> 17, "1_8" -> 8, "21" -> 21. */
    static Optional<Integer> parse(String raw) {
        String v = raw.replace('_', '.');
        if (v.startsWith("1.")) v = v.substring(2);
        try {
            int n = Integer.parseInt(v.split("\\.")[0]);
            return n >= 5 && n <= 40 ? Optional.of(n) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<Path> newestJar(Path dir) {
        for (String folder : List.of("target", "build/libs")) {
            Path d = dir.resolve(folder);
            if (!Files.isDirectory(d)) continue;
            try (Stream<Path> files = Files.list(d)) {
                Optional<Path> jar = files.filter(f -> f.toString().endsWith(".jar") && !f.toString().endsWith("-plain.jar"))
                        .max(Comparator.comparingLong(f -> f.toFile().lastModified()));
                if (jar.isPresent()) return jar;
            } catch (IOException ignored) {
                // skip
            }
        }
        return Optional.empty();
    }

    /**
     * Java version a jar's classes were compiled for (class-file major version - 44): the Spring Boot Start-Class when present,
     * otherwise the first application class.
     */
    public static Optional<Integer> fromJar(Path jar) {
        if (!Files.isRegularFile(jar)) return Optional.empty();
        try (JarFile file = new JarFile(jar.toFile())) {
            String startClass = file.getManifest() == null ? null : file.getManifest().getMainAttributes().getValue("Start-Class");
            if (startClass != null) {
                JarEntry entry = file.getJarEntry("BOOT-INF/classes/" + startClass.replace('.', '/') + ".class");
                if (entry != null) return classVersion(file, entry);
            }
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                String name = e.getName();
                if (name.endsWith(".class") && !name.endsWith("module-info.class") && !name.startsWith("org/springframework/boot/loader/")
                        && !name.startsWith("META-INF/")) {
                    return classVersion(file, e);
                }
            }
        } catch (IOException ignored) {
            // not a readable jar
        }
        return Optional.empty();
    }

    private static Optional<Integer> classVersion(JarFile file, JarEntry entry) throws IOException {
        try (InputStream in = file.getInputStream(entry)) {
            byte[] header = in.readNBytes(8);
            if (header.length < 8 || (header[0] & 0xff) != 0xCA || (header[1] & 0xff) != 0xFE) return Optional.empty();
            int major = ((header[6] & 0xff) << 8) | (header[7] & 0xff);
            return Optional.of(major - 44);
        }
    }

    /** Java version of a runtime image such as eclipse-temurin:21-jre, amazoncorretto:17, openjdk:25-jdk-slim. */
    public static Optional<Integer> fromImage(String image) {
        Matcher m = Pattern.compile("(?i)(temurin|corretto|openjdk|jdk|jre|java|zulu|liberica|semeru|graalvm|microsoft)[^:]*:([0-9]+)").matcher(image);
        return m.find() ? parse(m.group(2)) : Optional.empty();
    }
}
