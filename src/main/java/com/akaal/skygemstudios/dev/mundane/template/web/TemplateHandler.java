package com.akaal.skygemstudios.dev.mundane.template.web;

import com.akaal.skygemstudios.dev.mundane.common.web.ApiPaths;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestParams;
import com.akaal.skygemstudios.dev.mundane.common.web.RequestValidator;
import com.akaal.skygemstudios.dev.mundane.template.TemplateService;
import com.akaal.skygemstudios.dev.mundane.template.dto.CreateTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.DiffQuery;
import com.akaal.skygemstudios.dev.mundane.template.dto.ImportTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.SaveDraftRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplatePath;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateQuery;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateSummary;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateVersionInfo;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateVersionPath;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class TemplateHandler {

    private static final MediaType APPLICATION_YAML = MediaType.parseMediaType("application/yaml");

    private final TemplateService templateService;
    private final RequestValidator validator;

    // ---------- templates ----------

    public Mono<ServerResponse> list(ServerRequest request) {
        return Mono.fromCallable(() -> new TemplateQuery(
                        RequestParams.string(request, "engine"),
                        RequestParams.string(request, "category"),
                        RequestParams.string(request, "q")))
                .flatMap(validator::validate)
                .flatMap(query -> ServerResponse.ok()
                        .body(templateService.listTemplates(query), TemplateSummary.class));
    }

    public Mono<ServerResponse> create(ServerRequest request) {
        return validator.body(request, CreateTemplateRequest.class)
                .flatMap(templateService::createTemplate)
                .flatMap(created -> ServerResponse
                        .created(URI.create(ApiPaths.TEMPLATES + "/" + created.name()))
                        .bodyValue(created));
    }

    public Mono<ServerResponse> get(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.getTemplate(path.name()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> delete(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.deleteTemplate(path.name()))
                .then(ServerResponse.noContent().build());
    }

    // ---------- draft ----------

    public Mono<ServerResponse> getDraft(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.getDraft(path.name()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> saveDraft(ServerRequest request) {
        return templatePath(request)
                .zipWith(validator.body(request, SaveDraftRequest.class))
                .flatMap(t -> templateService.saveDraft(t.getT1().name(), t.getT2()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> discardDraft(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.discardDraft(path.name()))
                .then(ServerResponse.noContent().build());
    }

    public Mono<ServerResponse> validateDraft(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.validateDraft(path.name()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> previewDraft(ServerRequest request) {
        return templatePath(request)
                .zipWith(validator.body(request, PreviewRequest.class))
                .flatMap(t -> templateService.previewDraft(t.getT1().name(), t.getT2()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> publishDraft(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> templateService.publishDraft(path.name()))
                .flatMap(published -> ServerResponse
                        .created(URI.create("%s/%s/versions/%d".formatted(
                                ApiPaths.TEMPLATES, published.name(), published.version())))
                        .bodyValue(published));
    }

    // ---------- versions ----------

    public Mono<ServerResponse> listVersions(ServerRequest request) {
        return templatePath(request)
                .flatMap(path -> ServerResponse.ok()
                        .body(templateService.listVersions(path.name()), TemplateVersionInfo.class));
    }

    public Mono<ServerResponse> getVersion(ServerRequest request) {
        return versionPath(request)
                .flatMap(path -> templateService.getVersion(path.name(), path.versionNumber()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> deprecateVersion(ServerRequest request) {
        return versionPath(request)
                .flatMap(path -> templateService.deprecateVersion(path.name(), path.versionNumber()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> draftFromVersion(ServerRequest request) {
        return versionPath(request)
                .flatMap(path -> templateService.createDraftFromVersion(path.name(), path.versionNumber()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    public Mono<ServerResponse> diff(ServerRequest request) {
        return templatePath(request)
                .zipWith(Mono.fromCallable(() -> new DiffQuery(
                                RequestParams.integer(request, "from"),
                                RequestParams.integer(request, "to")))
                        .flatMap(validator::validate))
                .flatMap(t -> templateService.diff(t.getT1().name(), t.getT2().from(), t.getT2().to()))
                .flatMap(body -> ServerResponse.ok().bodyValue(body));
    }

    // ---------- import / export ----------

    public Mono<ServerResponse> importTemplate(ServerRequest request) {
        return validator.body(request, ImportTemplateRequest.class)
                .flatMap(templateService::importTemplate)
                .flatMap(imported -> ServerResponse
                        .created(URI.create(ApiPaths.TEMPLATES + "/" + imported.name()))
                        .bodyValue(imported));
    }

    public Mono<ServerResponse> exportVersion(ServerRequest request) {
        return versionPath(request)
                .flatMap(path -> templateService.exportVersion(path.name(), path.versionNumber())
                        .flatMap(yaml -> ServerResponse.ok()
                                .contentType(APPLICATION_YAML)
                                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                                        .filename("%s-v%s.yaml".formatted(path.name(), path.version()))
                                        .build().toString())
                                .bodyValue(yaml)));
    }

    // ---------- path variables ----------

    private Mono<TemplatePath> templatePath(ServerRequest request) {
        return validator.validate(new TemplatePath(request.pathVariable("name")));
    }

    private Mono<TemplateVersionPath> versionPath(ServerRequest request) {
        return validator.validate(new TemplateVersionPath(
                request.pathVariable("name"), request.pathVariable("version")));
    }
}
