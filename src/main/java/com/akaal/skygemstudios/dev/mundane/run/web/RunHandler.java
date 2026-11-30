package com.akaal.skygemstudios.dev.mundane.run.web;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestParams;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.run.RunService;
import com.akaal.skygemstudios.dev.mundane.run.dto.DeleteRunsRequest;
import com.akaal.skygemstudios.dev.mundane.run.dto.RerunQuery;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunPath;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunQuery;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunStatus;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunSummary;
import com.akaal.skygemstudios.dev.mundane.run.dto.StepLogPath;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Arrays;

@Component
@RequiredArgsConstructor
public class RunHandler {

    private final RunService runService;
    private final RequestValidator validator;

    public Mono<ServerResponse> list(ServerRequest request) {
        return Mono.fromCallable(() -> new RunQuery(
                        RequestParams.string(request, "pipeline"),
                        status(RequestParams.string(request, "status")),
                        RequestParams.string(request, "project"),
                        RequestParams.integer(request, "limit")))
                .flatMap(validator::validate)
                .flatMap(query -> ServerResponse.ok().body(runService.listRuns(query), RunSummary.class));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return path(request)
                .flatMap(path -> runService.getRun(path.runId()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> stream(ServerRequest request) {
        return path(request)
                .flatMap(path -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_EVENT_STREAM)
                        .body(BodyInserters.fromServerSentEvents(runService.stream(path.runId())
                                .map(event -> ServerSentEvent.builder(event)
                                        .event(event.type().name().toLowerCase())
                                        .build()))));
    }

    public Mono<ServerResponse> stepLog(ServerRequest request) {
        return Mono.fromCallable(() -> {
                    try {
                        return new StepLogPath(request.pathVariable("runId"), Integer.valueOf(request.pathVariable("index")));
                    } catch (NumberFormatException e) {
                        throw new RequestValidationException("index", "must be a whole number");
                    }
                })
                .flatMap(validator::validate)
                .flatMap(path -> runService.stepLog(path.runId(), path.index()))
                .flatMap(text -> ServerResponse.ok().contentType(MediaType.TEXT_PLAIN).bodyValue(text));
    }

    public Mono<ServerResponse> cancel(ServerRequest request) {
        return path(request)
                .flatMap(path -> runService.cancel(path.runId()))
                .then(ServerResponse.accepted().build());
    }

    public Mono<ServerResponse> rerun(ServerRequest request) {
        return path(request)
                .zipWith(Mono.fromCallable(() -> new RerunQuery(RequestParams.integer(request, "fromStep"))).flatMap(validator::validate))
                .flatMap(t -> runService.rerun(t.getT1().runId(), t.getT2().fromStep()))
                .flatMap(created -> ServerResponse.accepted()
                        .location(URI.create(ApiPaths.RUNS + "/" + created.id()))
                        .bodyValue(created));
    }

    public Mono<ServerResponse> delete(ServerRequest request) {
        return path(request)
                .flatMap(path -> runService.deleteRun(path.runId()))
                .then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> deleteMany(ServerRequest request) {
        return validator.body(request, DeleteRunsRequest.class)
                .flatMap(r -> runService.deleteRuns(r.ids()))
                .flatMap(result -> ServerResponse.ok().bodyValue(result));
    }

    private Mono<RunPath> path(ServerRequest request) {
        return validator.validate(new RunPath(request.pathVariable("runId")));
    }

    private static RunStatus status(String value) {
        if (value == null) return null;
        try {
            return RunStatus.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new RequestValidationException("status", "must be one of " + Arrays.toString(RunStatus.values()));
        }
    }
}
