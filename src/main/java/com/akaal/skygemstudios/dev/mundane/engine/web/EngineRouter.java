package com.akaal.skygemstudios.dev.mundane.engine.web;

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
public class EngineRouter {

    @Bean
    public RouterFunction<ServerResponse> engineRoutes(EngineHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.ENGINES, builder -> builder
                        .GET("", handler::list)
                        .GET("/{engineId}", handler::get)
                        .POST("/{engineId}/validate", contentType(APPLICATION_JSON), handler::validate))
                .filter(errorFilter)
                .build();
    }
}
