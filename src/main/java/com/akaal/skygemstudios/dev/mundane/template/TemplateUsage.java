package com.akaal.skygemstudios.dev.mundane.template;

/**
 * Implemented by whatever references templates (pipelines). Used to block deleting a template that is in use.
 */
public interface TemplateUsage {

    boolean isTemplateUsed(String templateName);
}
