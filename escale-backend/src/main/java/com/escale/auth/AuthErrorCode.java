package com.escale.auth;

import com.escale.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AuthErrorCode implements ErrorCode {

    /** Email inconnu, mot de passe erroné ou compte désactivé : volontairement indiscernables. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    /** Trop d'échecs successifs : compte verrouillé temporairement. */
    ACCOUNT_LOCKED(HttpStatus.UNAUTHORIZED),
    /** Jeton de rafraîchissement absent, inconnu, expiré, déjà utilisé ou session révoquée. */
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED),
    /** Le mot de passe actuel saisi lors d'un changement de mot de passe est incorrect (pas un 401 : la session reste valide). */
    INVALID_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST);

    private final HttpStatus status;

    AuthErrorCode(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
