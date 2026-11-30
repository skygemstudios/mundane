package com.akaal.skygemstudios.dev.mundane.port.web;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestParams;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.port.PortService;
import com.akaal.skygemstudios.dev.mundane.port.dto.PortPathParam;
import com.akaal.skygemstudios.dev.mundane.port.dto.PortQuery;
import com.akaal.skygemstudios.dev.mundane.port.dto.PortStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class PortRouter {

    @Bean
    public RouterFunction<ServerResponse> portRoutes(PortService ports, RequestValidator validator, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.PORTS, builder -> builder
                        .GET("/suggestions", request -> Mono.fromCallable(() -> new PortQuery(
                                        RequestParams.integer(request, "near"), RequestParams.integer(request, "count"), RequestParams.string(request, "project")))
                                .flatMap(validator::validate)
                                .flatMap(q -> ServerResponse.ok().body(
                                        ports.suggest(q.near() == null ? 8080 : q.near(), q.count() == null ? 5 : q.count(), q.project()), PortStatus.class)))
                        .GET("/{port}", request -> Mono.fromCallable(() -> {
                                    try {
                                        return new PortPathParam(Integer.valueOf(request.pathVariable("port")));
                                    } catch (NumberFormatException e) {
                                        throw new RequestValidationException("port", "must be a whole number");
                                    }
                                })
                                .flatMap(validator::validate)
                                .flatMap(p -> ports.check(p.port(), RequestParams.string(request, "project")))
                                .flatMap(s -> ServerResponse.ok().bodyValue(s))))
                .filter(errorFilter)
                .build();
    }
}
