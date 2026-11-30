package com.akaal.skygemstudios.dev.mundane.template.web;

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
public class TemplateRouter {

    @Bean
    public RouterFunction<ServerResponse> templateRoutes(TemplateHandler handler, ApiErrorFilter errorFilter) {
        return route()
                .path(ApiPaths.TEMPLATES, builder -> builder
                        // templates
                        .GET("", handler::list)
                        .POST("", contentType(APPLICATION_JSON), handler::create)
                        .POST("/import", contentType(APPLICATION_JSON), handler::importTemplate)
                        .GET("/{name}", handler::get)
                        .DELETE("/{name}", handler::delete)
                        // draft
                        .GET("/{name}/draft", handler::getDraft)
                        .PUT("/{name}/draft", contentType(APPLICATION_JSON), handler::saveDraft)
                        .DELETE("/{name}/draft", handler::discardDraft)
                        .POST("/{name}/draft/validate", handler::validateDraft)
                        .POST("/{name}/draft/preview", contentType(APPLICATION_JSON), handler::previewDraft)
                        .POST("/{name}/draft/publish", handler::publishDraft)
                        // versions
                        .GET("/{name}/versions", handler::listVersions)
                        .GET("/{name}/versions/{version}", handler::getVersion)
                        .POST("/{name}/versions/{version}/deprecate", handler::deprecateVersion)
                        .POST("/{name}/versions/{version}/draft", handler::draftFromVersion)
                        .GET("/{name}/versions/{version}/export", handler::exportVersion)
                        .GET("/{name}/diff", handler::diff))
                .filter(errorFilter)
                .build();
    }
}
