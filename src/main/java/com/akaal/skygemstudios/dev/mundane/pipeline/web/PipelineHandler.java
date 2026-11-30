package com.akaal.skygemstudios.dev.mundane.pipeline.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.pipeline.PipelineService;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.CreatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DuplicatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelinePath;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineSummary;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.RequiredVariable;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.StartPipelineRunRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.UpdatePipelineRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class PipelineHandler {

    private final PipelineService pipelineService;
    private final RequestValidator validator;

    public Mono<ServerResponse> list(ServerRequest request) {
        return ServerResponse.ok().body(pipelineService.listPipelines(), PipelineSummary.class);
    }

    public Mono<ServerResponse> create(ServerRequest request) {
        return validator.body(request, CreatePipelineRequest.class)
                .flatMap(pipelineService::createPipeline)
                .flatMap(p -> ServerResponse.created(URI.create(ApiPaths.PIPELINES + "/" + p.id())).bodyValue(p));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return path(request)
                .flatMap(path -> pipelineService.getPipeline(path.id()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> update(ServerRequest request) {
        return path(request)
                .zipWith(validator.body(request, UpdatePipelineRequest.class))
                .flatMap(t -> pipelineService.updatePipeline(t.getT1().id(), t.getT2()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> delete(ServerRequest request) {
        return path(request)
                .flatMap(path -> pipelineService.deletePipeline(path.id()))
                .then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> duplicate(ServerRequest request) {
        return path(request)
                .zipWith(validator.body(request, DuplicatePipelineRequest.class))
                .flatMap(t -> pipelineService.duplicatePipeline(t.getT1().id(), t.getT2()))
                .flatMap(p -> ServerResponse.created(URI.create(ApiPaths.PIPELINES + "/" + p.id())).bodyValue(p));
    }

    public Mono<ServerResponse> requiredVariables(ServerRequest request) {
        return path(request).flatMap(path -> ServerResponse.ok().body(pipelineService.requiredVariables(path.id()), RequiredVariable.class));
    }

    public Mono<ServerResponse> validate(ServerRequest request) {
        return path(request)
                .flatMap(path -> pipelineService.validatePipeline(path.id()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> dryRun(ServerRequest request) {
        return path(request)
                .zipWith(validator.body(request, StartPipelineRunRequest.class))
                .flatMap(t -> pipelineService.dryRun(t.getT1().id(), t.getT2()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> startRun(ServerRequest request) {
        return path(request)
                .zipWith(validator.body(request, StartPipelineRunRequest.class))
                .flatMap(t -> pipelineService.startRun(t.getT1().id(), t.getT2()))
                .flatMap(created -> ServerResponse.accepted()
                        .location(URI.create(ApiPaths.RUNS + "/" + created.id()))
                        .bodyValue(created));
    }

    private Mono<PipelinePath> path(ServerRequest request) {
        return validator.validate(new PipelinePath(request.pathVariable("id")));
    }
}
