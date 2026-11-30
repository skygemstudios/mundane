package com.akaal.skygemstudios.dev.mundane.pipeline.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * One step of a pipeline: a pinned template version plus its input values.
 *
 * @param version        published version number, or {@code draft}
 * @param inputs         input values; strings may use {@code {{vars.x}}}
 * @param vars           variables overridden for this step only, e.g. {@code projectDir: "{{vars.projectDir}}/backend"}
 * @param timeoutSeconds overrides the template's timeout when set
 */
public record PipelineStep(
        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Size(max = ValidationPatterns.NAME_MAX)
        @Pattern(regexp = ValidationPatterns.SLUG, message = ValidationPatterns.SLUG_MESSAGE)
        String template,

        @NotBlank
        @Pattern(regexp = ValidationPatterns.VERSION_OR_DRAFT, message = ValidationPatterns.VERSION_OR_DRAFT_MESSAGE)
        String version,

        @Size(max = 100)
        Map<String, Object> inputs,

        @Size(max = 50)
        Map<@Pattern(regexp = ValidationPatterns.IDENTIFIER, message = ValidationPatterns.IDENTIFIER_MESSAGE) String, @Size(max = 2000) String> vars,

        boolean continueOnError,

        @Positive
        @Max(86400)
        Integer timeoutSeconds
) {

    public PipelineStep {
        inputs = inputs == null ? Map.of() : inputs;
        vars = vars == null ? Map.of() : vars;
    }
}
