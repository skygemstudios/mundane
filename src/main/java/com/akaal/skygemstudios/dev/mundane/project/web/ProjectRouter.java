package com.akaal.skygemstudios.dev.mundane.project.web;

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
public class ProjectRouter {

    @Bean
    public RouterFunction<ServerResponse> projectRoutes(ProjectHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.PROJECTS, builder -> builder
                        .GET("", handler::list)
                        .POST("", contentType(APPLICATION_JSON), handler::create)
                        .GET("/{id}", handler::get)
                        .PUT("/{id}", contentType(APPLICATION_JSON), handler::update)
                        .DELETE("/{id}", handler::delete)
                        .POST("/{id}/runs", handler::run)
                        .POST("/{id}/dry-run", handler::dryRun))
                .filter(errorFilter)
                .build();
    }
}
