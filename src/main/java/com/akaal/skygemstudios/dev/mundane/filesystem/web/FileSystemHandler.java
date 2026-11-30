package com.akaal.skygemstudios.dev.mundane.filesystem.web;

import com.akaal.skygemstudios.dev.mundane.common.web.RequestParams;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.filesystem.FileSystemService;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.BrowseQuery;
import com.akaal.skygemstudios.dev.mundane.filesystem.dto.InspectRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class FileSystemHandler {

    private final FileSystemService fileSystemService;
    private final RequestValidator validator;

    public Mono<ServerResponse> browse(ServerRequest request) {
        return Mono.fromCallable(() -> new BrowseQuery(
                        RequestParams.string(request, "path"),
                        Boolean.parseBoolean(RequestParams.string(request, "showHidden"))))
                .flatMap(validator::validate)
                .flatMap(fileSystemService::browse)
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> inspect(ServerRequest request) {
        return validator.body(request, InspectRequest.class)
                .flatMap(fileSystemService::inspect)
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }
}
