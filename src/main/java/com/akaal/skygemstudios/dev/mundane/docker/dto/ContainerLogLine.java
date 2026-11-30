package com.akaal.skygemstudios.dev.mundane.docker.dto;

/**
 * @param timestamp when docker received the line (ISO-8601), null when unknown
 */
public record ContainerLogLine(String timestamp, String line) {
}
