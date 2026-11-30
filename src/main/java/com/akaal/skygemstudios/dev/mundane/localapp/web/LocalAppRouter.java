package com.akaal.skygemstudios.dev.mundane.localapp.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class LocalAppRouter {

    @Bean
    public RouterFunction<ServerResponse> localAppRoutes(LocalAppHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.APPS, builder -> builder
                        .GET("", handler::list)
                        .POST("/{id}/stop", handler::stop))
                .filter(errorFilter)
                .build();
    }
}
