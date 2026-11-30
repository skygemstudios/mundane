package com.akaal.skygemstudios.dev.mundane.run;

import com.akaal.skygemstudios.dev.mundane.run.dto.DeleteRunsResponse;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunCreated;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunDetail;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunEvent;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunQuery;
import com.akaal.skygemstudios.dev.mundane.run.dto.RunSummary;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Pipeline run history and control.
 */
public interface RunService {

    Flux<RunSummary> listRuns(RunQuery query);

    Mono<RunDetail> getRun(String runId);

    /** Replays past events then follows live ones; completes after the final RUN_STATUS event. */
    Flux<RunEvent> stream(String runId);

    Mono<String> stepLog(String runId, int stepIndex);

    Mono<Void> cancel(String runId);

    /** Runs the pipeline again with the same variables, skipping the steps before {@code fromStep}. */
    Mono<RunCreated> rerun(String runId, Integer fromStep);

    Mono<Void> deleteRun(String runId);

    /** Deletes several finished runs; running or unknown ones are skipped and reported. */
    Mono<DeleteRunsResponse> deleteRuns(List<String> runIds);
}
