package com.akaal.skygemstudios.dev.mundane.filesystem.dto;

import java.util.List;
import java.util.Map;

/**
 * Quick look at a project folder.
 *
 * @param markers       build files found, e.g. {@code pom.xml}, {@code build.gradle}, {@code package.json}
 * @param suggestedVars pipeline variables to pre-fill, e.g. {@code projectDir}, {@code appName}
 */
public record InspectResponse(
        String path,
        boolean exists,
        List<String> markers,
        Map<String, String> suggestedVars
) {
}
