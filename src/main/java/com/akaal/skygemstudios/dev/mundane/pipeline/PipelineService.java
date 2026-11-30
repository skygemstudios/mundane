package com.akaal.skygemstudios.dev.mundane.pipeline;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.CreatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DryRunResponse;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.DuplicatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineSummary;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.RequiredVariable;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.StartPipelineRunRequest;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.UpdatePipelineRequest;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PipelineService {

    Flux<PipelineSummary> listPipelines();

    Mono<PipelineDefinition> getPipeline(String name);

    Mono<PipelineDefinition> createPipeline(CreatePipelineRequest request);

    Mono<PipelineDefinition> updatePipeline(String name, UpdatePipelineRequest request);

    Mono<Void> deletePipeline(String name);

    Mono<PipelineDefinition> duplicatePipeline(String name, DuplicatePipelineRequest request);

    /** The variables the pipeline's steps use - exactly what a project running this pipeline must provide. */
    Flux<RequiredVariable> requiredVariables(String id);

    /** Static checks: templates and versions exist, required inputs set, variables declared. */
    Mono<ValidationReport> validatePipeline(String name);

    /** Renders every step with the given variables and runs all pre-run checks - executes nothing. */
    Mono<DryRunResponse> dryRun(String name, StartPipelineRunRequest request);

    /** Starts a run asynchronously; fails with 400 when required variables are missing. */
    Mono<RunCreated> startRun(String name, StartPipelineRunRequest request);
}
