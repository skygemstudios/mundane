package com.akaal.skygemstudios.dev.mundane.template.dto;

import java.util.List;

public record TemplateDetail(TemplateSummary summary, List<TemplateVersionInfo> versions) {
}
