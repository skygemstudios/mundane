package com.akaal.skygemstudios.dev.mundane.docker.web;

import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.docker.DockerService;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerAction;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerPath;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ImageInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ImagePath;
import com.akaal.skygemstudios.dev.mundane.docker.dto.PortPath;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class DockerHandler {

    private final DockerService dockerService;
    private final RequestValidator validator;

    public Mono<ServerResponse> status(ServerRequest request) {
        return dockerService.status().flatMap(s -> ServerResponse.ok().bodyValue(s));
    }

    public Mono<ServerResponse> containers(ServerRequest request) {
        boolean all = request.queryParam("all").map(Boolean::parseBoolean).orElse(true);
        return ServerResponse.ok().body(dockerService.containers(all), ContainerInfo.class);
    }

    public Mono<ServerResponse> details(ServerRequest request) {
        return container(request).flatMap(path -> dockerService.containerDetails(path.id())).flatMap(d -> ServerResponse.ok().bodyValue(d));
    }

    public Mono<ServerResponse> start(ServerRequest request) {
        return action(request, ContainerAction.START);
    }

    public Mono<ServerResponse> stop(ServerRequest request) {
        return action(request, ContainerAction.STOP);
    }

    public Mono<ServerResponse> restart(ServerRequest request) {
        return action(request, ContainerAction.RESTART);
    }

    private Mono<ServerResponse> action(ServerRequest request, ContainerAction action) {
        return container(request)
                .flatMap(path -> dockerService.containerAction(path.id(), action))
                .flatMap(c -> ServerResponse.ok().bodyValue(c));
    }

    public Mono<ServerResponse> removeContainer(ServerRequest request) {
        return container(request)
                .flatMap(path -> dockerService.removeContainer(path.id()))
                .then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> logs(ServerRequest request) {
        return container(request).flatMap(path -> ServerResponse.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(BodyInserters.fromServerSentEvents(dockerService.logs(path.id())
                        .map(line -> ServerSentEvent.builder(line).event("log").build()))));
    }

    public Mono<ServerResponse> images(ServerRequest request) {
        return ServerResponse.ok().body(dockerService.images(), ImageInfo.class);
    }

    public Mono<ServerResponse> removeImage(ServerRequest request) {
        return validator.validate(new ImagePath(request.pathVariable("id")))
                .flatMap(path -> dockerService.removeImage(path.id()))
                .then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> port(ServerRequest request) {
        return Mono.fromCallable(() -> {
                    try {
                        return new PortPath(Integer.valueOf(request.pathVariable("port")));
                    } catch (NumberFormatException e) {
                        throw new RequestValidationException("port", "must be a whole number");
                    }
                })
                .flatMap(validator::validate)
                .flatMap(path -> dockerService.portAvailable(path.port()))
                .flatMap(p -> ServerResponse.ok().bodyValue(p));
    }

    private Mono<ContainerPath> container(ServerRequest request) {
        return validator.validate(new ContainerPath(request.pathVariable("id")));
    }
}
