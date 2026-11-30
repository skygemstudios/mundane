package com.akaal.skygemstudios.dev.mundane.run.web;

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
public class RunRouter {

    @Bean
    public RouterFunction<ServerResponse> runRoutes(RunHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.RUNS, builder -> builder
                        .GET("", handler::list)
                        .POST("/delete", contentType(APPLICATION_JSON), handler::deleteMany)
                        .GET("/{runId}", handler::get)
                        .GET("/{runId}/stream", handler::stream)
                        .GET("/{runId}/steps/{index}/log", handler::stepLog)
                        .POST("/{runId}/cancel", handler::cancel)
                        .POST("/{runId}/rerun", handler::rerun)
                        .DELETE("/{runId}", handler::delete))
                .filter(errorFilter)
                .build();
    }
}
