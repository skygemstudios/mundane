package com.akaal.skygemstudios.dev.mundane.system.dto;

import java.util.List;

public record SystemInfoResponse(
        String dataDirectory,
        String operatingSystem,
        String javaVersion,
        List<String> availableShells,
        boolean dockerReachable
) {
}
