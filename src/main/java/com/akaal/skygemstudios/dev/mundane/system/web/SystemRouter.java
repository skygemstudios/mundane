package com.akaal.skygemstudios.dev.mundane.system.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class SystemRouter {

    @Bean
    public RouterFunction<ServerResponse> systemRoutes(SystemHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.SYSTEM, builder -> builder
                        .GET("/health", handler::health)
                        .GET("/info", handler::info))
                .filter(errorFilter)
                .build();
    }
}
