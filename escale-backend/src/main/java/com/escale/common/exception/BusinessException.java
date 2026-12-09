package com.escale.common.exception;

/**
 * Violation d'une règle métier (transition de statut interdite, dossier clôturé, etc.).
 * Les modules peuvent préciser un {@link ErrorCode} dédié et son statut HTTP.
 */
public class BusinessException extends EscaleException {

    public BusinessException(String message) {
        super(CommonErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
