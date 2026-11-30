package com.akaal.skygemstudios.dev.mundane.detect.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.detect.DetectionService;
import com.akaal.skygemstudios.dev.mundane.detect.dto.DetectRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.scheduler.Schedulers;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.web.reactive.function.server.RequestPredicates.contentType;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class DetectRouter {

    /** POST /api/detect {values} -> {variable: {value, source}} */
    @Bean
    public RouterFunction<ServerResponse> detectRoutes(DetectionService detection, RequestValidator validator, ApiErrorFilter errorFilter) {
        return route()
                .POST(ApiPaths.BASE + "/detect", contentType(APPLICATION_JSON), request -> validator.body(request, DetectRequest.class)
                        .publishOn(Schedulers.boundedElastic())
                        .map(r -> detection.detectAll(r.variables(), r.values()))
                        .flatMap(result -> ServerResponse.ok().bodyValue(result)))
                .filter(errorFilter)
                .build();
    }
}
