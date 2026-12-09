package com.escale.common.exception;

public class ResourceNotFoundException extends EscaleException {

    public ResourceNotFoundException(String message) {
        super(CommonErrorCode.RESOURCE_NOT_FOUND, message);
    }

    /** Ex. {@code ResourceNotFoundException.of("Client", id)} → « Client introuvable : 42 ». */
    public static ResourceNotFoundException of(String resourceName, Object identifier) {
        return new ResourceNotFoundException("%s introuvable : %s".formatted(resourceName, identifier));
    }
}
