package com.akaal.skygemstudios.dev.mundane.template.dto;

import java.time.Instant;

/**
 * @param verified all test cases passed for this version
 */
public record TemplateVersionInfo(int version, TemplateStatus status, Instant publishedAt, boolean verified) {
}
