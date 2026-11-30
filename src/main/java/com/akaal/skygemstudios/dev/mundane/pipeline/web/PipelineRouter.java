package com.akaal.skygemstudios.dev.mundane.pipeline.web;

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
public class PipelineRouter {

    @Bean
    public RouterFunction<ServerResponse> pipelineRoutes(PipelineHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.PIPELINES, builder -> builder
                        .GET("", handler::list)
                        .POST("", contentType(APPLICATION_JSON), handler::create)
                        .GET("/{id}", handler::get)
                        .GET("/{id}/variables", handler::requiredVariables)
                        .PUT("/{id}", contentType(APPLICATION_JSON), handler::update)
                        .DELETE("/{id}", handler::delete)
                        .POST("/{id}/duplicate", contentType(APPLICATION_JSON), handler::duplicate)
                        .POST("/{id}/validate", handler::validate)
                        .POST("/{id}/dry-run", contentType(APPLICATION_JSON), handler::dryRun)
                        .POST("/{id}/runs", contentType(APPLICATION_JSON), handler::startRun))
                .filter(errorFilter)
                .build();
    }
}
