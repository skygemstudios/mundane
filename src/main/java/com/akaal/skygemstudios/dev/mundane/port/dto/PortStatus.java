package com.akaal.skygemstudios.dev.mundane.port.dto;

/**
 * @param available nothing listens on it and no other project has reserved it
 * @param usedBy    who holds it, e.g. "java (pid 1234)", "container orders-db", "project Shop (backendPort)"
 * @param kind      PROCESS, CONTAINER or PROJECT when taken; SELF when the project's own container holds it (a deploy replaces it); null when free
 */
public record PortStatus(int port, boolean available, String usedBy, String kind) {
}
