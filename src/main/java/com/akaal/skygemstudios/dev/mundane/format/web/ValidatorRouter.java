package com.akaal.skygemstudios.dev.mundane.format.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiErrorFilter;
import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.format.FormatValidators;
import com.akaal.skygemstudios.dev.mundane.format.ValidatorInfo;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration(proxyBeanMethods = false)
public class ValidatorRouter {

    @Bean
    public RouterFunction<ServerResponse> validatorRoutes(FormatValidators validators, ApiErrorFilter errorFilter) {
        return route()
                .GET(ApiPaths.BASE + "/validators", request -> ServerResponse.ok().body(
                        Mono.fromCallable(validators::describe).subscribeOn(Schedulers.boundedElastic()).flatMapMany(Flux::fromIterable),
                        ValidatorInfo.class))
                .filter(errorFilter)
                .build();
    }
}
