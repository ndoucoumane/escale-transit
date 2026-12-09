package com.escale.user.service;

import java.util.Locale;

/** Forme canonique des emails (unicité insensible à la casse, garantie aussi par la base). */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
