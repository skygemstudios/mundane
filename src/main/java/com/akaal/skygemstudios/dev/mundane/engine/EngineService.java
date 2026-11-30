package com.akaal.skygemstudios.dev.mundane.engine;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineSummary;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineValidateRequest;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface EngineService {

    Flux<EngineSummary> listEngines();

    /**
     * @throws com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException if the engine is unknown
     */
    Mono<EngineDescriptor> getEngine(String engineId);

    Mono<ValidationReport> validate(String engineId, EngineValidateRequest request);
}
