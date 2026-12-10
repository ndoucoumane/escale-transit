package com.escale.transit.validation;

import java.util.Locale;
import java.util.regex.Pattern;

import com.escale.common.exception.ValidationException;

/**
 * Numéros de conteneur ISO 6346 : code propriétaire (3 lettres), catégorie (U, J ou Z),
 * numéro de série (6 chiffres) et chiffre de contrôle. Ex. {@code MSCU1234565}.
 */
public final class ContainerNumbers {

    private static final Pattern FORMAT = Pattern.compile("^[A-Z]{3}[UJZ][0-9]{7}$");
    private static final Pattern SEPARATORS = Pattern.compile("[\\s\\-./]");

    private ContainerNumbers() {
    }

    /** Majuscules, sans espace ni séparateur ; vérifie le format et, si demandé, le chiffre de contrôle. */
    public static String normalize(String value, boolean verifyCheckDigit, String field) {
        String normalized = SEPARATORS.matcher(value.trim()).replaceAll("").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(normalized).matches()) {
            throw ValidationException.ofField(field,
                    "Numéro de conteneur invalide : 4 lettres (dont U, J ou Z en 4e position) suivies de 7 chiffres attendues.");
        }
        if (verifyCheckDigit && checkDigit(normalized) != normalized.charAt(10) - '0') {
            throw ValidationException.ofField(field,
                    "Chiffre de contrôle ISO 6346 incorrect pour %s (vérifiez la saisie).".formatted(normalized));
        }
        return normalized;
    }

    /** Valeurs des lettres A à Z : de 10 à 38 en sautant les multiples de 11 (A=10, B=12, ..., Z=38). */
    private static final int[] LETTER_VALUES = new int[26];

    static {
        int value = 10;
        for (int i = 0; i < LETTER_VALUES.length; i++) {
            if (value % 11 == 0) {
                value++;
            }
            LETTER_VALUES[i] = value++;
        }
    }

    /**
     * Chiffre de contrôle ISO 6346 : somme des valeurs des 10 premiers caractères pondérées par 2^position,
     * modulo 11 (un reste de 10 donne 0).
     */
    static int checkDigit(String number) {
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            char c = number.charAt(i);
            int value = Character.isDigit(c) ? c - '0' : LETTER_VALUES[c - 'A'];
            sum += value << i;
        }
        return sum % 11 % 10;
    }
}
