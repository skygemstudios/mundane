package com.akaal.skygemstudios.dev.mundane.docker.dto;

public record DockerStatusResponse(boolean available, String clientVersion, String serverVersion, String message) {
}
