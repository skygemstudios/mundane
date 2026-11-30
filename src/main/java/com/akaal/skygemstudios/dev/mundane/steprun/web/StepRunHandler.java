package com.akaal.skygemstudios.dev.mundane.steprun.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.steprun.StepRunService;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StartStepRunRequest;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunPath;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class StepRunHandler {

    private final StepRunService stepRunService;
    private final RequestValidator validator;

    public Mono<ServerResponse> start(ServerRequest request) {
        return validator.body(request, StartStepRunRequest.class)
                .flatMap(stepRunService::start)
                .flatMap(created -> ServerResponse.accepted()
                        .location(URI.create(ApiPaths.STEP_RUNS + "/" + created.id()))
                        .bodyValue(created));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return path(request)
                .flatMap(path -> stepRunService.get(path.id()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> stream(ServerRequest request) {
        return path(request)
                .flatMap(path -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_EVENT_STREAM)
                        .body(BodyInserters.fromServerSentEvents(stepRunService.stream(path.id())
                                .map(event -> ServerSentEvent.builder(event)
                                        .event(event.type().name().toLowerCase())
                                        .build()))));
    }

    public Mono<ServerResponse> log(ServerRequest request) {
        return path(request)
                .flatMap(path -> stepRunService.log(path.id()))
                .flatMap(text -> ServerResponse.ok().contentType(MediaType.TEXT_PLAIN).bodyValue(text));
    }

    public Mono<ServerResponse> cancel(ServerRequest request) {
        return path(request)
                .flatMap(path -> stepRunService.cancel(path.id()))
                .then(ServerResponse.accepted().build());
    }

    private Mono<StepRunPath> path(ServerRequest request) {
        return validator.validate(new StepRunPath(request.pathVariable("id")));
    }
}
