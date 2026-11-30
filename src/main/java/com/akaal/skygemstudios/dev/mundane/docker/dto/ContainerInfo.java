package com.akaal.skygemstudios.dev.mundane.docker.dto;

/**
 * @param state          running, exited, created, paused...
 * @param status         human readable, e.g. "Up 5 minutes"
 * @param ports          e.g. "0.0.0.0:8080->8080/tcp"
 * @param composeProject docker compose project the container belongs to, null for standalone containers
 * @param composeService compose service name, null for standalone containers
 */
public record ContainerInfo(String id, String name, String image, String state, String status, String ports, String createdAt,
                            String composeProject, String composeService, String networks) {
}
