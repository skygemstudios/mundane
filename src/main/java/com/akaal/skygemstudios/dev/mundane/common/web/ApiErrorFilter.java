package com.akaal.skygemstudios.dev.mundane.common.web;

import com.akaal.skygemstudios.dev.mundane.common.exception.RequestValidationException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException;
import com.akaal.skygemstudios.dev.mundane.common.exception.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.HandlerFilterFunction;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

import java.net.URI;

/**
 * Maps exceptions raised by handlers / services to RFC 9457 problem responses.
 * Applied to every router with {@code .filter(apiErrorFilter)}.
 */
@Slf4j
@Component
public class ApiErrorFilter implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    @Override
    public Mono<ServerResponse> filter(ServerRequest request, HandlerFunction<ServerResponse> next) {
        return Mono.defer(() -> next.handle(request))
                .onErrorResume(ex -> toResponse(request, ex));
    }

    private Mono<ServerResponse> toResponse(ServerRequest request, Throwable ex) {
        ProblemDetail problem = switch (ex) {
            case RequestValidationException e -> {
                ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
                p.setTitle("Validation failed");
                p.setProperty("errors", e.getViolations());
                yield p;
            }
            case ServerWebInputException e -> {
                ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getReason());
                p.setTitle("Malformed request");
                yield p;
            }
            case ResourceNotFoundException e -> ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
            case ResourceConflictException e -> ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
            case ServiceUnavailableException e -> ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
            case UnsupportedOperationException e ->
                    ProblemDetail.forStatusAndDetail(HttpStatus.NOT_IMPLEMENTED, "This operation is not implemented yet");
            default -> {
                log.error("Unhandled error for {} {}", request.method(), request.path(), ex);
                yield ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
            }
        };
        problem.setInstance(URI.create(request.path()));
        return ServerResponse.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyValue(problem);
    }
}
