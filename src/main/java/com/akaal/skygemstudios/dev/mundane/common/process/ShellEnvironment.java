package com.akaal.skygemstudios.dev.mundane.common.process;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * PATH handling for executed scripts. Apps started from an IDE or launcher on macOS often get a minimal PATH,
 * so well-known tool folders (Homebrew, /usr/local) are appended when they exist.
 */
public final class ShellEnvironment {

    private static final List<String> EXTRA_DIRS = List.of("/opt/homebrew/bin", "/opt/homebrew/sbin", "/usr/local/bin", "/usr/bin", "/bin", "/usr/sbin", "/sbin");

    private ShellEnvironment() {
    }

    public static String path() {
        Set<String> dirs = new LinkedHashSet<>();
        String current = System.getenv("PATH");
        if (current != null) {
            for (String d : current.split(File.pathSeparator)) if (!d.isBlank()) dirs.add(d);
        }
        EXTRA_DIRS.stream().filter(d -> Files.isDirectory(Path.of(d))).forEach(dirs::add);
        return String.join(File.pathSeparator, dirs);
    }

    public static Optional<Path> which(String command) {
        for (String dir : path().split(File.pathSeparator)) {
            Path candidate = Path.of(dir, command);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    public static void apply(Map<String, String> environment) {
        environment.put("PATH", path());
    }
}
