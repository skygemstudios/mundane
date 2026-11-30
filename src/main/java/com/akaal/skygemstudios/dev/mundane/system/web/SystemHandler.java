package com.akaal.skygemstudios.dev.mundane.system.web;

import com.akaal.skygemstudios.dev.mundane.system.SystemService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class SystemHandler {

    private final SystemService systemService;

    public Mono<ServerResponse> health(ServerRequest request) {
        return systemService.health().flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> info(ServerRequest request) {
        return systemService.info().flatMap(body -> ServerResponse.ok().bodyValue(body));
    }
}
