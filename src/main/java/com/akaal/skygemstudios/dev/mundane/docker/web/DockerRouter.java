package com.akaal.skygemstudios.dev.mundane.docker.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class DockerRouter {

    @Bean
    public RouterFunction<ServerResponse> dockerRoutes(DockerHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.DOCKER, builder -> builder
                        .GET("/status", handler::status)
                        .GET("/containers", handler::containers)
                        .GET("/containers/{id}", handler::details)
                        .POST("/containers/{id}/start", handler::start)
                        .POST("/containers/{id}/stop", handler::stop)
                        .POST("/containers/{id}/restart", handler::restart)
                        .DELETE("/containers/{id}", handler::removeContainer)
                        .GET("/containers/{id}/logs/stream", handler::logs)
                        .GET("/images", handler::images)
                        .DELETE("/images/{id}", handler::removeImage)
                        .GET("/ports/{port}/available", handler::port))
                .filter(errorFilter)
                .build();
    }
}
