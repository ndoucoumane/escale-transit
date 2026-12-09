package com.escale.common.exception;

public class DuplicateResourceException extends EscaleException {

    public DuplicateResourceException(String message) {
        super(CommonErrorCode.DUPLICATE_RESOURCE, message);
    }
}
