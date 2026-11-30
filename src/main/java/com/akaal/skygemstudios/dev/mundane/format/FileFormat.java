package com.akaal.skygemstudios.dev.mundane.format;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * File formats the File engine knows how to check.
 */
public enum FileFormat {
    DOCKERFILE("dockerfile", "dockerfile"),
    COMPOSE("compose", "yaml"),
    YAML("yaml", "yaml"),
    JSON("json", "json"),
    NGINX("nginx", "plaintext"),
    PROPERTIES("properties", "ini"),
    IGNORE("ignore", "plaintext"),
    TEXT("text", "plaintext");

    private final String id;
    private final String editorLanguage;

    FileFormat(String id, String editorLanguage) {
        this.id = id;
        this.editorLanguage = editorLanguage;
    }

    @JsonValue
    public String id() {
        return id;
    }

    public String editorLanguage() {
        return editorLanguage;
    }

    public static List<String> ids() {
        return Arrays.stream(values()).map(FileFormat::id).toList();
    }

    public static FileFormat from(Object value) {
        String v = String.valueOf(value).toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(f -> f.id.equals(v)).findFirst().orElse(TEXT);
    }
}
