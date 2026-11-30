package com.akaal.skygemstudios.dev.mundane.port;

import com.akaal.skygemstudios.dev.mundane.port.dto.PortStatus;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Free / taken ports on this machine: listening processes, Docker containers and ports other projects reserved.
 */
public interface PortService {

    Mono<PortStatus> check(int port, String projectId);

    /** Free ports from {@code near} upwards. */
    Flux<PortStatus> suggest(int near, int count, String projectId);
}
