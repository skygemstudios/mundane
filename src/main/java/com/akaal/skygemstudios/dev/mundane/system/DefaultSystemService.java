package com.akaal.skygemstudios.dev.mundane.system;

import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.docker.DockerCli;
import com.akaal.skygemstudios.dev.mundane.system.dto.SystemHealthResponse;
import com.akaal.skygemstudios.dev.mundane.system.dto.SystemInfoResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.info.BuildProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DefaultSystemService implements SystemService {

    private final MundaneProperties properties;
    private final ObjectProvider<BuildProperties> buildProperties;
    private final DockerCli docker;

    @Override
    public Mono<SystemHealthResponse> health() {
        String version = buildProperties.getIfAvailable() != null ? buildProperties.getObject().getVersion() : "dev";
        return Mono.just(new SystemHealthResponse("UP", version));
    }

    @Override
    public Mono<SystemInfoResponse> info() {
        return Mono.fromCallable(() -> {
            List<String> shells = List.of("bash", "sh", "zsh").stream()
                    .filter(s -> Files.isExecutable(Path.of("/bin", s)) || Files.isExecutable(Path.of("/usr/bin", s)))
                    .toList();
            boolean dockerUp = docker.available();
            return new SystemInfoResponse(properties.dataDir().toString(),
                    System.getProperty("os.name") + " " + System.getProperty("os.version"),
                    System.getProperty("java.version"), shells, dockerUp);
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
