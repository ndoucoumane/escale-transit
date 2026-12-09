package com.escale.common.util;

import java.util.Locale;
import java.util.regex.Pattern;

/** Normalisations de saisie appliquées par les services avant persistance. */
public final class TextNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern IDENTIFIER_SEPARATORS = Pattern.compile("[\\s.\\-/]");

    private TextNormalizer() {
    }

    /** Supprime les espaces de bord ; une valeur vide devient null. */
    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Comme {@link #trimToNull(String)}, en réduisant les espaces internes multiples à un seul. */
    public static String collapseWhitespace(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : WHITESPACE.matcher(trimmed).replaceAll(" ");
    }

    public static String lowerCaseOrNull(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    /** Identifiant administratif (NINEA, NIF...) : majuscules, sans espace ni séparateur. */
    public static String identifierOrNull(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : IDENTIFIER_SEPARATORS.matcher(trimmed).replaceAll("").toUpperCase(Locale.ROOT);
    }
}
