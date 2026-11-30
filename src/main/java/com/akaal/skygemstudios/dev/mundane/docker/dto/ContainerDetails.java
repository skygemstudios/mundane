package com.akaal.skygemstudios.dev.mundane.docker.dto;

import java.util.List;
import java.util.Map;

/**
 * Details of one container ({@code docker inspect}), shown when a container is opened.
 *
 * @param health    healthy / unhealthy / starting, null without a HEALTHCHECK
 * @param ports     "host -> container" mappings
 * @param mounts    "source -> destination" mappings
 * @param envNames  environment variable names only (values may be secrets)
 */
public record ContainerDetails(
        String id,
        String name,
        String image,
        String state,
        String health,
        Integer exitCode,
        String createdAt,
        String startedAt,
        String finishedAt,
        String restartPolicy,
        int restartCount,
        String command,
        List<String> ports,
        List<String> networks,
        List<String> mounts,
        List<String> envNames,
        Map<String, String> labels
) {
}
