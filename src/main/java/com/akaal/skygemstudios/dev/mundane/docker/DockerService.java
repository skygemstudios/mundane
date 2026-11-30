package com.akaal.skygemstudios.dev.mundane.docker;

import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerAction;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerDetails;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ContainerLogLine;
import com.akaal.skygemstudios.dev.mundane.docker.dto.DockerStatusResponse;
import com.akaal.skygemstudios.dev.mundane.docker.dto.ImageInfo;
import com.akaal.skygemstudios.dev.mundane.docker.dto.PortAvailability;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Local Docker containers and images. Signals {@link com.akaal.skygemstudios.dev.mundane.common.exception.ServiceUnavailableException}
 * when Docker is not running.
 */
public interface DockerService {

    Mono<DockerStatusResponse> status();

    Flux<ContainerInfo> containers(boolean all);

    Mono<ContainerDetails> containerDetails(String id);

    Mono<ContainerInfo> containerAction(String id, ContainerAction action);

    Mono<Void> removeContainer(String id);

    /** Last 200 lines, then follows new output until the client disconnects. */
    Flux<ContainerLogLine> logs(String id);

    Flux<ImageInfo> images();

    Mono<Void> removeImage(String id);

    Mono<PortAvailability> portAvailable(int port);
}
