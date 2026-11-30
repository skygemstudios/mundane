package com.akaal.skygemstudios.dev.mundane.detect.dto;

/**
 * @param value  the value to use, e.g. "25"
 * @param source where it was found, e.g. "pom.xml (Java 25)"
 */
public record DetectedValue(String value, String source) {
}
