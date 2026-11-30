package com.akaal.skygemstudios.dev.mundane.run.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * @param fromStep index of the first step to execute again; earlier steps are skipped. Null = first failed step.
 */
public record RerunQuery(@Min(0) @Max(99) Integer fromStep) {
}
