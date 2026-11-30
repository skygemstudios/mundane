package com.akaal.skygemstudios.dev.mundane.system;

import com.akaal.skygemstudios.dev.mundane.system.dto.SystemHealthResponse;
import com.akaal.skygemstudios.dev.mundane.system.dto.SystemInfoResponse;
import reactor.core.publisher.Mono;

public interface SystemService {

    Mono<SystemHealthResponse> health();

    Mono<SystemInfoResponse> info();
}
