package com.akaal.skygemstudios.dev.mundane.common.web;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException.FieldViolation;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import reactor.core.publisher.Mono;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Jakarta Bean Validation for functional endpoints (where {@code @Valid} is not applied automatically).
 */
@Component
@RequiredArgsConstructor
public class RequestValidator {

    private final Validator validator;

    /**
     * Reads the request body as {@code type}, fails if it is missing, then validates it.
     */
    public <T> Mono<T> body(ServerRequest request, Class<T> type) {
        return request.bodyToMono(type)
                .switchIfEmpty(Mono.error(() -> new RequestValidationException("body", "request body is required")))
                .flatMap(this::validate);
    }

    /**
     * Validates any object (request body, path-variable record, query record).
     */
    public <T> Mono<T> validate(T target) {
        return Mono.fromCallable(() -> validateNow(target));
    }

    /**
     * Synchronous variant, throws {@link RequestValidationException} on failure.
     */
    public <T> T validateNow(T target) {
        Set<ConstraintViolation<T>> violations = validator.validate(target);
        if (!violations.isEmpty()) {
            List<FieldViolation> fieldViolations = violations.stream()
                    .map(v -> new FieldViolation(field(v.getPropertyPath().toString()), v.getMessage(), v.getInvalidValue()))
                    .sorted(Comparator.comparing(FieldViolation::field))
                    .toList();
            throw new RequestValidationException(fieldViolations);
        }
        return target;
    }

    /** "pipelineIds[0].<list element>" -> "pipelineIds[0]", "variables<K>[bad name].<map key>" -> "variables[bad name]". */
    static String field(String path) {
        return path.replaceAll("\\.<[^>]+>", "").replaceAll("<[KV]>", "");
    }
}
