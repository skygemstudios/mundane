package com.akaal.skygemstudios.dev.mundane.engine;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineSummary;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineValidateRequest;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateContent;
import com.akaal.skygemstudios.dev.mundane.template.core.TemplateValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
@RequiredArgsConstructor
public class DefaultEngineService implements EngineService {

    private final EngineRegistry registry;
    private final TemplateValidator validator;

    @Override
    public Flux<EngineSummary> listEngines() {
        return Flux.fromIterable(registry.all())
                .map(e -> e.describe())
                .map(d -> new EngineSummary(d.id(), d.name(), d.version(), d.description()));
    }

    @Override
    public Mono<EngineDescriptor> getEngine(String engineId) {
        return Mono.fromCallable(() -> registry.get(engineId).describe());
    }

    @Override
    public Mono<ValidationReport> validate(String engineId, EngineValidateRequest request) {
        return Mono.fromCallable(() -> {
                    registry.get(engineId);
                    return validator.validate(new TemplateContent(engineId, request.inputs(), request.body()));
                })
                .subscribeOn(Schedulers.boundedElastic());
    }
}
