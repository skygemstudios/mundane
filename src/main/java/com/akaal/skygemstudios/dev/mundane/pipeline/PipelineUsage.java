package com.akaal.skygemstudios.dev.mundane.pipeline;

import java.util.List;

/**
 * Implemented by whatever references pipelines (projects). Used to block deleting a pipeline that is in use.
 */
public interface PipelineUsage {

    /** Names of the things using the pipeline (empty when unused). */
    List<String> usedBy(String pipelineId);
}
