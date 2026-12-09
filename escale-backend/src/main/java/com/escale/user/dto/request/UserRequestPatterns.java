package com.escale.user.dto.request;

final class UserRequestPatterns {

    /** Format international toléré : chiffres, espaces, +, -, ., parenthèses. */
    static final String PHONE = "^\\+?[0-9 ().-]{6,30}$";

    private UserRequestPatterns() {
    }
}
