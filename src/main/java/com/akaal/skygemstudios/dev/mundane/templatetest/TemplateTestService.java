package com.akaal.skygemstudios.dev.mundane.templatetest;

import com.akaal.skygemstudios.dev.mundane.templatetest.dto.SaveTestsRequest;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TemplateTestCase;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunCreated;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunDetail;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TestRunEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Test cases of templates. Each case runs in a throw-away sandbox; a published version whose tests all pass
 * is marked verified.
 */
public interface TemplateTestService {

    Flux<TemplateTestCase> getTests(String templateName);

    Flux<TemplateTestCase> saveTests(String templateName, SaveTestsRequest request);

    /** @param version a published version number or {@code draft} */
    Mono<TestRunCreated> runTests(String templateName, String version);

    Mono<TestRunDetail> getTestRun(String id);

    Flux<TestRunEvent> stream(String id);
}
