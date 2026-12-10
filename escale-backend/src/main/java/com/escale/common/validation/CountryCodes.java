package com.escale.common.validation;

import java.util.Locale;
import java.util.Set;

import com.escale.common.exception.ValidationException;

/** Codes pays ISO 3166-1 alpha-2. */
public final class CountryCodes {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

    private CountryCodes() {
    }

    /**
     * Normalise en majuscules et vérifie l'existence du code dans la liste ISO.
     *
     * @return le code normalisé, ou null si la valeur est absente
     */
    public static String normalizeOrNull(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ISO_COUNTRIES.contains(normalized)) {
            throw ValidationException.ofField(field, "Code pays ISO inconnu : " + normalized);
        }
        return normalized;
    }
}
