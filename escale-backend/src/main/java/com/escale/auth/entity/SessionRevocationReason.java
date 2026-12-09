package com.escale.auth.entity;

public enum SessionRevocationReason {
    LOGOUT,
    REFRESH_TOKEN_REUSE,
    USER_DISABLED,
    PASSWORD_CHANGED,
    PASSWORD_RESET
}
