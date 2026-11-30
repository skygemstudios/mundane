package com.akaal.skygemstudios.dev.mundane.port.dto;

import com.akaal.skygemstudios.dev.mundane.common.validation.ValidationPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * @param near    preferred port; suggestions start here
 * @param count   how many free ports to suggest
 * @param project project id whose own values should not count as taken
 */
public record PortQuery(
        @Min(1) @Max(65535) Integer near,
        @Min(1) @Max(20) Integer count,
        @Pattern(regexp = ValidationPatterns.SLUG, message = "must be a project id") String project
) {
}
