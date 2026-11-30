package com.akaal.skygemstudios.dev.mundane.engine.web;

import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.engine.EngineService;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EnginePath;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineSummary;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineValidateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class EngineHandler {

    private final EngineService engineService;
    private final RequestValidator validator;

    public Mono<ServerResponse> list(ServerRequest request) {
        return ServerResponse.ok().body(engineService.listEngines(), EngineSummary.class);
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return validator.validate(path(request))
                .flatMap(path -> engineService.getEngine(path.engineId()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> validate(ServerRequest request) {
        return validator.validate(path(request))
                .zipWith(validator.body(request, EngineValidateRequest.class))
                .flatMap(t -> engineService.validate(t.getT1().engineId(), t.getT2()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    private EnginePath path(ServerRequest request) {
        return new EnginePath(request.pathVariable("engineId"));
    }
}
