package com.akaal.skygemstudios.dev.mundane.engine;

import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.engine.spi.TemplateEngine;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * All {@link TemplateEngine} beans, by id.
 */
@Component
public class EngineRegistry {

    private final Map<String, TemplateEngine> engines = new LinkedHashMap<>();

    public EngineRegistry(List<TemplateEngine> engines) {
        engines.stream()
                .sorted(Comparator.comparing(TemplateEngine::id))
                .forEach(engine -> {
                    if (this.engines.putIfAbsent(engine.id(), engine) != null) {
                        throw new IllegalStateException("Duplicate template engine id " + engine.id());
                    }
                });
    }

    public Collection<TemplateEngine> all() {
        return engines.values();
    }

    public Optional<TemplateEngine> find(String id) {
        return Optional.ofNullable(id).map(engines::get);
    }

    public TemplateEngine get(String id) {
        return find(id).orElseThrow(() -> new ResourceNotFoundException("Engine", id));
    }
}
