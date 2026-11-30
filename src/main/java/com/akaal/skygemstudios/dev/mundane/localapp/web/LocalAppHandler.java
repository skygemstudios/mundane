package com.akaal.skygemstudios.dev.mundane.localapp.web;

import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.localapp.LocalAppService;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.AppPath;
import com.akaal.skygemstudios.dev.mundane.localapp.dto.LocalApp;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class LocalAppHandler {

    private final LocalAppService service;
    private final RequestValidator validator;

    public Mono<ServerResponse> list(ServerRequest request) {
        boolean all = request.queryParam("all").map(Boolean::parseBoolean).orElse(false);
        return ServerResponse.ok().body(service.scan(all), LocalApp.class);
    }

    public Mono<ServerResponse> stop(ServerRequest request) {
        return validator.validate(new AppPath(request.pathVariable("id")))
                .flatMap(path -> service.stop(path.id()))
                .then(ServerResponse.accepted().build());
    }
}
