package com.akaal.skygemstudios.dev.mundane.templatetest.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplatePath;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateVersionPath;
import com.akaal.skygemstudios.dev.mundane.templatetest.TemplateTestService;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.SaveTestsRequest;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TemplateTestCase;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunCreated;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunPath;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class TemplateTestHandler {

    private final TemplateTestService testService;
    private final RequestValidator validator;

    public Mono<ServerResponse> getTests(ServerRequest request) {
        return template(request).flatMap(path -> ServerResponse.ok().body(testService.getTests(path.name()), TemplateTestCase.class));
    }

    public Mono<ServerResponse> saveTests(ServerRequest request) {
        return template(request)
                .zipWith(validator.body(request, SaveTestsRequest.class))
                .flatMap(t -> ServerResponse.ok().body(testService.saveTests(t.getT1().name(), t.getT2()), TemplateTestCase.class));
    }

    public Mono<ServerResponse> runDraftTests(ServerRequest request) {
        return template(request).flatMap(path -> testService.runTests(path.name(), "draft")).flatMap(this::accepted);
    }

    public Mono<ServerResponse> runVersionTests(ServerRequest request) {
        return validator.validate(new TemplateVersionPath(request.pathVariable("name"), request.pathVariable("version")))
                .flatMap(path -> testService.runTests(path.name(), path.version()))
                .flatMap(this::accepted);
    }

    public Mono<ServerResponse> getTestRun(ServerRequest request) {
        return testRun(request).flatMap(path -> testService.getTestRun(path.id())).flatMap(d -> ServerResponse.ok().bodyValue(d));
    }

    public Mono<ServerResponse> streamTestRun(ServerRequest request) {
        return testRun(request).flatMap(path -> ServerResponse.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(BodyInserters.fromServerSentEvents(testService.stream(path.id())
                        .map(e -> ServerSentEvent.builder(e).event(e.type().toLowerCase()).build()))));
    }

    private Mono<ServerResponse> accepted(TestRunCreated created) {
        return ServerResponse.accepted().location(URI.create(ApiPaths.TEST_RUNS + "/" + created.id())).bodyValue(created);
    }

    private Mono<TemplatePath> template(ServerRequest request) {
        return validator.validate(new TemplatePath(request.pathVariable("name")));
    }

    private Mono<TestRunPath> testRun(ServerRequest request) {
        return validator.validate(new TestRunPath(request.pathVariable("id")));
    }
}
