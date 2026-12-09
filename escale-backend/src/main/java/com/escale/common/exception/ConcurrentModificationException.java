package com.escale.common.exception;

/** La ressource a été modifiée par quelqu'un d'autre depuis sa lecture par le client (HTTP 409). */
public class ConcurrentModificationException extends EscaleException {

    public ConcurrentModificationException(String message) {
        super(CommonErrorCode.CONCURRENT_MODIFICATION, message);
    }
}
