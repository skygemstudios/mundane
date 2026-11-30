package com.akaal.skygemstudios.dev.mundane.template.core;

/**
 * A {@code {{name}}} occurrence inside a template text.
 *
 * @param name    full key, e.g. {@code skipTests} or {@code vars.projectDir}
 * @param line    1-based line inside the text
 * @param section true for {@code {{#name}}} / {@code {{^name}}}
 */
public record Placeholder(String name, int line, boolean section) {

    public static final String VARS_PREFIX = "vars.";

    public boolean isVariable() {
        return name.startsWith(VARS_PREFIX) || name.equals("vars");
    }

    /** Root input name ({@code a.b} -> {@code a}). */
    public String root() {
        int dot = name.indexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }
}
