package com.akaal.skygemstudios.dev.mundane.filesystem.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Size;

/**
 * Query of {@code GET /api/fs/browse?path=}. A missing path means the user's home directory.
 */
public record BrowseQuery(
        @Size(max = ValidationPatterns.PATH_MAX)
        String path,

        boolean showHidden
) {
}
