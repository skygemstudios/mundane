package com.akaal.skygemstudios.dev.mundane.templatetest.web;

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
public class TemplateTestRouter {

    @Bean
    public RouterFunction<ServerResponse> templateTestRoutes(TemplateTestHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .GET(ApiPaths.TEMPLATES + "/{name}/tests", handler::getTests)
                .PUT(ApiPaths.TEMPLATES + "/{name}/tests", contentType(APPLICATION_JSON), handler::saveTests)
                .POST(ApiPaths.TEMPLATES + "/{name}/draft/tests/run", handler::runDraftTests)
                .POST(ApiPaths.TEMPLATES + "/{name}/versions/{version}/tests/run", handler::runVersionTests)
                .GET(ApiPaths.TEST_RUNS + "/{id}", handler::getTestRun)
                .GET(ApiPaths.TEST_RUNS + "/{id}/stream", handler::streamTestRun)
                .filter(errorFilter)
                .build();
    }
}
