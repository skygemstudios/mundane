package com.akaal.skygemstudios.dev.mundane.filesystem;

import com.akaal.skygemstudios.dev.mundane.filesystem.dto.BrowseQuery;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.BrowseResponse;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.InspectRequest;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.InspectResponse;
import reactor.core.publisher.Mono;

/**
 * Read-only access to local folders for the folder picker and project inspection.
 */
public interface FileSystemService {

    Mono<BrowseResponse> browse(BrowseQuery query);

    Mono<InspectResponse> inspect(InspectRequest request);
}
