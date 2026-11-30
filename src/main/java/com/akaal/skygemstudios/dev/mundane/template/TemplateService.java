package com.akaal.skygemstudios.dev.mundane.template;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationReport;
import com.akaal.skygemstudios.dev.mundane.template.dto.CreateTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.ImportTemplateRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.PreviewResponse;
import com.akaal.skygemstudios.dev.mundane.template.dto.SaveDraftRequest;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDetail;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDiff;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateQuery;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateSummary;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateVersionInfo;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Template storage and lifecycle (draft -> published -> deprecated).
 * Implementations signal {@link com.akaal.skygemstudios.dev.mundane.common.exception.ResourceNotFoundException}
 * and {@link com.akaal.skygemstudios.dev.mundane.common.exception.ResourceConflictException} for missing / conflicting state.
 */
public interface TemplateService {

    Flux<TemplateSummary> listTemplates(TemplateQuery query);

    Mono<TemplateDefinition> createTemplate(CreateTemplateRequest request);

    Mono<TemplateDetail> getTemplate(String name);

    /** Fails with a conflict if a pipeline still uses the template. */
    Mono<Void> deleteTemplate(String name);

    // ---- draft ----

    Mono<TemplateDefinition> getDraft(String name);

    Mono<TemplateDefinition> saveDraft(String name, SaveDraftRequest request);

    Mono<Void> discardDraft(String name);

    Mono<ValidationReport> validateDraft(String name);

    Mono<PreviewResponse> previewDraft(String name, PreviewRequest request);

    /** Fails with a conflict if the draft has validation errors. */
    Mono<TemplateDefinition> publishDraft(String name);

    // ---- versions ----

    Flux<TemplateVersionInfo> listVersions(String name);

    Mono<TemplateDefinition> getVersion(String name, int version);

    Mono<TemplateVersionInfo> deprecateVersion(String name, int version);

    /** Starts a new draft from an existing version (edit / restore). */
    Mono<TemplateDefinition> createDraftFromVersion(String name, int version);

    Mono<TemplateDiff> diff(String name, int fromVersion, int toVersion);

    // ---- import / export ----

    Mono<TemplateDefinition> importTemplate(ImportTemplateRequest request);

    /** @return the version as YAML text */
    Mono<String> exportVersion(String name, int version);
}
