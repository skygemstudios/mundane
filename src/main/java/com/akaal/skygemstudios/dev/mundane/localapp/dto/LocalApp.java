package com.akaal.skygemstudios.dev.mundane.localapp.dto;

import java.util.List;

/**
 * An application listening on one or more TCP ports.
 *
 * @param id          {@code pid-<pid>} or {@code container-<name>}
 * @param framework   e.g. "Spring Boot 4.2.0", "React 19 · Vite", "Next.js"
 * @param health      Spring Boot actuator status (UP, DOWN...) when available
 * @param workingDir  project folder of a local process
 * @param projectId   Mundane project whose projectDir matches the working directory
 * @param self        this is Mundane itself
 * @param stoppable   Mundane may stop it (not itself, only Java / Node processes or containers)
 */
public record LocalApp(
        String id,
        AppKind kind,
        AppSource source,
        String name,
        String framework,
        List<Integer> ports,
        String url,
        String health,
        Integer pid,
        String uptime,
        String workingDir,
        String command,
        String containerName,
        String image,
        String projectId,
        String projectName,
        boolean self,
        boolean stoppable,
        /** apps this one talks to (outgoing) */
        java.util.List<AppLink> links
) {
}
