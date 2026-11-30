package com.akaal.skygemstudios.dev.mundane.steprun;

import com.akaal.skygemstudios.dev.mundane.steprun.dto.StartStepRunRequest;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunCreated;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunDetail;
import com.akaal.skygemstudios.dev.mundane.steprun.dto.StepRunEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Executes single templates and exposes their progress.
 */
public interface StepRunService {

    /** Starts the run asynchronously and returns immediately. */
    Mono<StepRunCreated> start(StartStepRunRequest request);

    Mono<StepRunDetail> get(String id);

    /** Replays past events then follows live ones; completes after the terminal STATUS event. */
    Flux<StepRunEvent> stream(String id);

    Mono<String> log(String id);

    Mono<Void> cancel(String id);
}
