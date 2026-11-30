package com.akaal.skygemstudios.dev.mundane.localapp;

import com.akaal.skygemstudios.dev.mundane.localapp.dto.LocalApp;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Boot and React applications running on this machine (processes and Docker containers).
 */
public interface LocalAppService {

    /** @param all also include other Java / Node processes and any other listener */
    Flux<LocalApp> scan(boolean all);

    /** Stops a local process (gracefully, then forced) or a container. Refuses to stop Mundane itself. */
    Mono<Void> stop(String id);
}
