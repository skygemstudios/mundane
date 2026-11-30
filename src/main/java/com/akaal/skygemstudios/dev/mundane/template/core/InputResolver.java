package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.model.Severity;
import com.akaal.skygemstudios.dev.mundane.common.model.ValidationIssue;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Turns raw input values (from the UI, a pipeline step or defaults) into typed values, checking type, required,
 * pattern and enum options.
 */
@Component
public class InputResolver {

    public Resolution resolve(List<InputDefinition> definitions, Map<String, Object> provided) {
        Map<String, Object> values = new LinkedHashMap<>();
        List<ValidationIssue> issues = new ArrayList<>();
        Map<String, Object> raw = provided == null ? Map.of() : provided;
        for (InputDefinition def : definitions) {
            Object value = raw.containsKey(def.name()) && !isBlank(raw.get(def.name())) ? raw.get(def.name()) : def.defaultValue();
            if (isBlank(value)) {
                if (def.required()) {
                    issues.add(error(def.name(), "is required"));
                }
                values.put(def.name(), def.type() == com.akaal.skygemstudios.dev.mundane.common.model.InputType.BOOLEAN ? false : "");
                continue;
            }
            try {
                values.put(def.name(), coerce(def, value));
            } catch (IllegalArgumentException e) {
                issues.add(error(def.name(), e.getMessage()));
            }
        }
        return new Resolution(values, issues);
    }

    /**
     * @throws IllegalArgumentException with a user-facing message when the value does not fit the input
     */
    public Object coerce(InputDefinition def, Object value) {
        Object typed = switch (def.type()) {
            case STRING, PATH -> String.valueOf(value);
            case NUMBER -> number(value);
            case PORT -> {
                BigDecimal n = number(value);
                if (n.scale() > 0 || n.intValue() < 1 || n.intValue() > 65535) {
                    throw new IllegalArgumentException("must be a port between 1 and 65535");
                }
                yield n.intValue();
            }
            case BOOLEAN -> {
                if (value instanceof Boolean b) yield b;
                String s = String.valueOf(value).trim().toLowerCase();
                if (!s.equals("true") && !s.equals("false")) throw new IllegalArgumentException("must be true or false");
                yield Boolean.parseBoolean(s);
            }
            case ENUM -> {
                String s = String.valueOf(value);
                if (def.options() == null || !def.options().contains(s)) {
                    throw new IllegalArgumentException("must be one of " + def.options());
                }
                yield s;
            }
            case LIST -> value instanceof List<?> l ? l
                    : Arrays.stream(String.valueOf(value).split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
            case MAP -> {
                if (!(value instanceof Map<?, ?> m)) throw new IllegalArgumentException("must be a map of key/value pairs");
                yield m;
            }
        };
        if (def.pattern() != null && !def.pattern().isBlank() && (typed instanceof String s)) {
            try {
                if (!Pattern.compile(def.pattern()).matcher(s).matches()) {
                    throw new IllegalArgumentException("must match " + def.pattern());
                }
            } catch (PatternSyntaxException e) {
                throw new IllegalArgumentException("has an invalid pattern: " + e.getDescription());
            }
        }
        return typed;
    }

    private static BigDecimal number(Object value) {
        try {
            return value instanceof Number n ? new BigDecimal(n.toString()) : new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("must be a number");
        }
    }

    private static boolean isBlank(Object value) {
        return value == null || (value instanceof String s && s.isBlank());
    }

    private static ValidationIssue error(String input, String message) {
        return new ValidationIssue(Severity.ERROR, "inputs." + input, null, "Input '" + input + "' " + message, null);
    }

    /**
     * @param values typed values for every declared input
     * @param issues problems with the provided values (empty when all is fine)
     */
    public record Resolution(Map<String, Object> values, List<ValidationIssue> issues) {

        public boolean hasErrors() {
            return issues.stream().anyMatch(i -> i.severity() == Severity.ERROR);
        }
    }
}
