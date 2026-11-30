package com.akaal.skygemstudios.dev.mundane.project.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestParams;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.project.ProjectService;
import com.akaal.skygemstudios.dev.mundane.project.dto.CreateProjectRequest;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDetail;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectPath;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectRunQuery;
import com.akaal.skygemstudios.dev.mundane.project.dto.UpdateProjectRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class ProjectHandler {

    private final ProjectService projectService;
    private final RequestValidator validator;

    public Mono<ServerResponse> list(ServerRequest request) {
        return ServerResponse.ok().body(projectService.listProjects(), ProjectDetail.class);
    }

    public Mono<ServerResponse> create(ServerRequest request) {
        return validator.body(request, CreateProjectRequest.class)
                .flatMap(projectService::createProject)
                .flatMap(p -> ServerResponse.created(URI.create(ApiPaths.PROJECTS + "/" + p.id())).bodyValue(p));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return path(request).flatMap(p -> projectService.getProject(p.id())).flatMap(d -> ServerResponse.ok().bodyValue(d));
    }

    public Mono<ServerResponse> update(ServerRequest request) {
        return path(request)
                .zipWith(validator.body(request, UpdateProjectRequest.class))
                .flatMap(t -> projectService.updateProject(t.getT1().id(), t.getT2()))
                .flatMap(d -> ServerResponse.ok().bodyValue(d));
    }

    public Mono<ServerResponse> delete(ServerRequest request) {
        return path(request).flatMap(p -> projectService.deleteProject(p.id())).then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> run(ServerRequest request) {
        return path(request)
                .zipWith(validator.validate(new ProjectRunQuery(RequestParams.string(request, "pipeline"))))
                .flatMap(t -> projectService.runProject(t.getT1().id(), t.getT2().pipeline()))
                .flatMap(created -> ServerResponse.accepted().location(URI.create(ApiPaths.RUNS + "/" + created.id())).bodyValue(created));
    }

    public Mono<ServerResponse> dryRun(ServerRequest request) {
        return path(request)
                .zipWith(validator.validate(new ProjectRunQuery(RequestParams.string(request, "pipeline"))))
                .flatMap(t -> projectService.dryRunProject(t.getT1().id(), t.getT2().pipeline()))
                .flatMap(d -> ServerResponse.ok().bodyValue(d));
    }

    private Mono<ProjectPath> path(ServerRequest request) {
        return validator.validate(new ProjectPath(request.pathVariable("id")));
    }
}
