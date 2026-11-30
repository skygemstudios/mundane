package com.akaal.skygemstudios.dev.mundane.run.dto;

import java.util.List;

/**
 * @param skipped runs that were not deleted, with the reason (still running, not found)
 */
public record DeleteRunsResponse(List<String> deleted, List<Skipped> skipped) {

    public record Skipped(String id, String reason) {
    }
}
