package com.akaal.skygemstudios.dev.mundane.steprun.web;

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
public class StepRunRouter {

    @Bean
    public RouterFunction<ServerResponse> stepRunRoutes(StepRunHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.STEP_RUNS, builder -> builder
                        .POST("", contentType(APPLICATION_JSON), handler::start)
                        .GET("/{id}", handler::get)
                        .GET("/{id}/stream", handler::stream)
                        .GET("/{id}/log", handler::log)
                        .POST("/{id}/cancel", handler::cancel))
                .filter(errorFilter)
                .build();
    }
}
