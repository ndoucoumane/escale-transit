package com.escale.common.exception;

/** Authentification absente ou invalide (HTTP 401). */
public class UnauthorizedException extends EscaleException {

    public UnauthorizedException(String message) {
        super(CommonErrorCode.UNAUTHORIZED, message);
    }
}
