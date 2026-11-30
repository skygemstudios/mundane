package com.akaal.skygemstudios.dev.mundane.template.core;

import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mustache rendering of template bodies (JMustache, the engine behind Spring Boot's Mustache support).
 * Every string value of the body - including those nested in maps and lists - is a Mustache template.
 * The context holds the template inputs at top level and pipeline variables under {@code vars}.
 */
@Component
public class TemplateRenderer {

    private static final Pattern TOKEN = Pattern.compile("\\{\\{\\{?\\s*([#^/&]?)\\s*([A-Za-z_][\\w.]*)\\s*}?}}");
    private static final Pattern LINE = Pattern.compile("line (\\d+)");

    private final Mustache.Compiler compiler = Mustache.compiler().escapeHTML(false).defaultValue("");

    /** Renders every string inside {@code body}. */
    public Map<String, Object> render(Map<String, Object> body, Map<String, Object> inputs, Map<String, Object> vars) {
        Map<String, Object> context = new LinkedHashMap<>(inputs == null ? Map.of() : inputs);
        context.put("vars", vars == null ? Map.of() : vars);
        @SuppressWarnings("unchecked")
        Map<String, Object> rendered = (Map<String, Object>) renderValue(body, context);
        return rendered;
    }

    public String renderText(String text, Map<String, Object> context) {
        return compiler.compile(text).execute(context);
    }

    private Object renderValue(Object value, Map<String, Object> context) {
        return switch (value) {
            case String s -> renderText(s, context);
            case Map<?, ?> map -> {
                Map<String, Object> out = new LinkedHashMap<>();
                map.forEach((k, v) -> out.put(String.valueOf(k), renderValue(v, context)));
                yield out;
            }
            case List<?> list -> list.stream().map(v -> renderValue(v, context)).toList();
            case null -> null;
            default -> value;
        };
    }

    /** All placeholders of a text, with line numbers. Closing tags ({@code {{/x}}}) are not reported. */
    public List<Placeholder> placeholders(String text) {
        List<Placeholder> found = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher m = TOKEN.matcher(lines[i]);
            while (m.find()) {
                String kind = m.group(1);
                if (!"/".equals(kind)) {
                    found.add(new Placeholder(m.group(2), i + 1, "#".equals(kind) || "^".equals(kind)));
                }
            }
        }
        return found;
    }

    /** A Mustache syntax error (e.g. unclosed section), with its line if known. */
    public Optional<ParseError> parseError(String text) {
        try {
            compiler.compile(text);
            return Optional.empty();
        } catch (MustacheException e) { // includes MustacheParseException
            Matcher m = LINE.matcher(String.valueOf(e.getMessage()));
            Integer line = m.find() ? Integer.valueOf(m.group(1)) : null;
            return Optional.of(new ParseError(e.getMessage(), line));
        }
    }

    public record ParseError(String message, Integer line) {
    }
}
