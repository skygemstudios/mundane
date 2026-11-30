package com.akaal.skygemstudios.dev.mundane.common.validation;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Turns free-text names into URL- and file-safe ids ("Orders API → Docker" -> "orders-api-docker").
 */
public final class Slugs {

    private Slugs() {
    }

    public static String slugify(String text, String fallback) {
        String ascii = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (slug.length() > 56) slug = slug.substring(0, 56).replaceAll("-+$", "");
        return slug.isEmpty() ? fallback : slug;
    }
}
