package com.escale.security;

import com.escale.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** Raisons d'un refus d'authentification, permettant au frontend de réagir (rafraîchir, se reconnecter). */
public enum SecurityErrorCode implements ErrorCode {

    /** Jeton d'accès expiré : le client doit appeler /auth/refresh. */
    TOKEN_EXPIRED,
    /** Jeton d'accès mal formé, falsifié ou émis par un tiers. */
    INVALID_TOKEN,
    /** Session révoquée (déconnexion, désactivation, changement de mot de passe) : reconnexion nécessaire. */
    SESSION_REVOKED;

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.UNAUTHORIZED;
    }
}
