package com.akaal.skygemstudios.dev.mundane.engine.spi;

import java.util.Map;

/**
 * A template body after defaults were applied and every placeholder was substituted - exactly what gets executed.
 */
public record RenderedStep(String engine, Map<String, Object> body) {
}
