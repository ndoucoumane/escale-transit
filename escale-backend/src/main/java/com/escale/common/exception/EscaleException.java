package com.escale.common.exception;

import java.util.Objects;

/**
 * Racine des exceptions applicatives. Le message est destiné à l'utilisateur final
 * et ne doit contenir aucune information technique interne.
 */
public abstract class EscaleException extends RuntimeException {

    private final transient ErrorCode errorCode;

    protected EscaleException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    protected EscaleException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
