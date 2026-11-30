package com.akaal.skygemstudios.dev.mundane.engine.spi;

import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import com.akaal.skygemstudios.dev.mundane.engine.dto.EngineDescriptor;

import java.util.List;

/**
 * A kind of step ("Command Script", "File", "Docker Build"...). Implement this interface and register it as a
 * Spring bean to add a new template kind - the API and the UI pick it up from {@link #describe()}.
 * <p>
 * Shared concerns are handled outside the engine: JSON Schema validation of the body (from the descriptor),
 * Mustache parsing, placeholder checks, input coercion, rendering and storage.
 */
public interface TemplateEngine {

    /** Id, fields (JSON Schema), UI hints, guidelines and example. Must be constant. */
    EngineDescriptor describe();

    default String id() {
        return describe().id();
    }

    /** Engine-specific checks of a template definition, on top of the shared ones. */
    List<ValidationIssue> validate(TemplateContent content);

    /** Checks on the final rendered step before it runs (syntax, paths, tools available...). */
    List<ValidationIssue> validateRendered(RenderedStep step);

    /** Executes the step, blocking until it finishes. Must honour cancellation and stream output via the context. */
    StepRunResult execute(RenderedStep step, ExecutionContext context);
}
