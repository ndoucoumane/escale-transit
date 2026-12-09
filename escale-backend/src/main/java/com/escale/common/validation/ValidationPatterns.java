package com.escale.common.validation;

/** Expressions régulières partagées par les DTO de requête. */
public final class ValidationPatterns {

    /** Format international toléré : chiffres, espaces, +, -, ., parenthèses. */
    public static final String PHONE = "^\\+?[0-9 ().-]{6,30}$";

    /** Code pays ISO 3166-1 alpha-2 (la casse est normalisée par le service). */
    public static final String COUNTRY_CODE = "^[A-Za-z]{2}$";

    private ValidationPatterns() {
    }
}
