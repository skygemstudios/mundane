package com.akaal.skygemstudios.dev.mundane.filesystem.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.web.reactive.function.server.RequestPredicates.contentType;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class FileSystemRouter {

    @Bean
    public RouterFunction<ServerResponse> fileSystemRoutes(FileSystemHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.FILE_SYSTEM, builder -> builder
                        .GET("/browse", handler::browse)
                        .POST("/inspect", contentType(APPLICATION_JSON), handler::inspect))
                .filter(errorFilter)
                .build();
    }
}
