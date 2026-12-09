package com.escale.common.exception;

/** Utilisateur authentifié mais non autorisé à effectuer l'opération (HTTP 403). */
public class ForbiddenException extends EscaleException {

    public ForbiddenException(String message) {
        super(CommonErrorCode.FORBIDDEN, message);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
