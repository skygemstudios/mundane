package com.akaal.skygemstudios.dev.mundane.project;

import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DryRunResponse;
import com.akaal.skygemstudios.dev.mundane.project.dto.CreateProjectRequest;
import com.akaal.skygemstudios.dev.mundane.project.dto.ProjectDetail;
import com.akaal.skygemstudios.dev.mundane.project.dto.UpdateProjectRequest;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProjectService {

    Flux<ProjectDetail> listProjects();

    Mono<ProjectDetail> getProject(String id);

    Mono<ProjectDetail> createProject(CreateProjectRequest request);

    Mono<ProjectDetail> updateProject(String id, UpdateProjectRequest request);

    Mono<Void> deleteProject(String id);

    /**
     * Runs one of the project's pipelines with the project's variables.
     *
     * @param pipelineId may be null when the project has exactly one pipeline
     */
    Mono<RunCreated> runProject(String id, String pipelineId);

    /** Renders one of the project's pipelines with the project's values and runs every pre-run check - executes nothing. */
    Mono<DryRunResponse> dryRunProject(String id, String pipelineId);
}
