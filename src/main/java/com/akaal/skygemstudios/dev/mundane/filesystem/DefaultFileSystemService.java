package com.akaal.skygemstudios.dev.mundane.filesystem;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.BrowseQuery;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.BrowseResponse;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.FileSystemEntry;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.InspectRequest;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.InspectResponse;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Read-only folder browsing for the folder picker, plus a quick look at a project folder.
 */
@Service
public class DefaultFileSystemService implements FileSystemService {

    private static final List<String> MARKERS =
            List.of("pom.xml", "mvnw", "build.gradle", "build.gradle.kts", "gradlew", "package.json", "Dockerfile", "docker-compose.yml");

    @Override
    public Mono<BrowseResponse> browse(BrowseQuery query) {
        return Mono.fromCallable(() -> {
            Path dir = Path.of(query.path() == null ? System.getProperty("user.home") : query.path()).toAbsolutePath().normalize();
            if (!Files.isDirectory(dir)) {
                throw new ResourceNotFoundException("Directory", dir.toString());
            }
            try (Stream<Path> children = Files.list(dir)) {
                List<FileSystemEntry> entries = children
                        .filter(p -> query.showHidden() || !p.getFileName().toString().startsWith("."))
                        .map(p -> new FileSystemEntry(p.getFileName().toString(), p.toString(), Files.isDirectory(p)))
                        .sorted(Comparator.comparing(FileSystemEntry::directory).reversed()
                                .thenComparing(FileSystemEntry::name, String.CASE_INSENSITIVE_ORDER))
                        .toList();
                return new BrowseResponse(dir.toString(), dir.getParent() == null ? null : dir.getParent().toString(), entries);
            } catch (IOException e) {
                throw new ResourceNotFoundException("Directory", dir.toString());
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<InspectResponse> inspect(InspectRequest request) {
        return Mono.fromCallable(() -> {
            Path dir = Path.of(request.path()).toAbsolutePath().normalize();
            boolean exists = Files.isDirectory(dir);
            List<String> found = exists ? MARKERS.stream().filter(m -> Files.exists(dir.resolve(m))).toList() : List.of();
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("projectDir", dir.toString());
            vars.put("appName", dir.getFileName() == null ? "app" : dir.getFileName().toString().toLowerCase());
            return new InspectResponse(dir.toString(), exists, found, vars);
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
