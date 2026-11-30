package com.akaal.skygemstudios.dev.mundane.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

/**
 * Serves the React UI's index.html for client-side routes (e.g. /templates/maven-build) when the UI is packaged in the jar.
 * API calls and files with an extension (assets) are not matched.
 */
@Configuration(proxyBeanMethods = false)
public class SpaRouter {

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    public RouterFunction<ServerResponse> spaRoutes(@Value("classpath:/static/index.html") Resource index) {
        return route(GET("/**").and(request -> !request.path().startsWith("/api") && !request.path().contains(".")),
                request -> index.exists()
                        ? ServerResponse.ok().contentType(MediaType.TEXT_HTML).bodyValue(index)
                        : ServerResponse.notFound().build());
    }
}
