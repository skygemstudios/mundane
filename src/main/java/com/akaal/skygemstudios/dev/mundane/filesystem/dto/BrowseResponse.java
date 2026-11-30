package com.akaal.skygemstudios.dev.mundane.filesystem.dto;

import java.util.List;

/**
 * @param parent parent directory, null at the file system root
 */
public record BrowseResponse(String path, String parent, List<FileSystemEntry> entries) {
}
