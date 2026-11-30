package com.akaal.skygemstudios.dev.mundane.common.web;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import org.springframework.web.reactive.function.server.ServerRequest;

/**
 * Helpers for reading typed query parameters; type errors surface as validation errors (HTTP 400).
 */
public final class RequestParams {

    private RequestParams() {
    }

    public static String string(ServerRequest request, String name) {
        return request.queryParam(name).filter(v -> !v.isBlank()).orElse(null);
    }

    public static Integer integer(ServerRequest request, String name) {
        String value = string(request, name);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            throw new RequestValidationException(name, "must be a whole number");
        }
    }
}
