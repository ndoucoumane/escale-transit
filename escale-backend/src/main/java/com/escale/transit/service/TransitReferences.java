package com.escale.transit.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Pattern;

import com.escale.common.exception.ValidationException;
import com.escale.common.util.TextNormalizer;

/** Normalisation des références documentaires (déclarations, BL) et contrôles de dates partagés. */
final class TransitReferences {

    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern FORMAT = Pattern.compile("^[A-Z0-9][A-Z0-9/-]*$");

    private TransitReferences() {
    }

    /** Majuscules, sans espace ; lettres, chiffres, « / » et « - » uniquement. */
    static String documentNumber(String value, String field) {
        String normalized = SPACES.matcher(value.trim()).replaceAll("").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(normalized).matches()) {
            throw ValidationException.ofField(field, "Seuls les lettres, chiffres, « / » et « - » sont autorisés.");
        }
        return normalized;
    }

    /** Pour une recherche par fragment sur des numéros normalisés. */
    static String searchFragment(String value) {
        return SPACES.matcher(value.trim()).replaceAll("").toUpperCase(Locale.ROOT);
    }

    static String upperOrNull(String value) {
        String collapsed = TextNormalizer.collapseWhitespace(value);
        return collapsed == null ? null : collapsed.toUpperCase(Locale.ROOT);
    }

    static void notInFuture(LocalDate date, Clock clock, ZoneId zone, String field) {
        if (date != null && date.isAfter(clock.instant().atZone(zone).toLocalDate())) {
            throw ValidationException.ofField(field, "La date ne peut pas être dans le futur.");
        }
    }
}
