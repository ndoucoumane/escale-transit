package com.escale.common.exception;

import java.util.List;

/**
 * Erreur de validation détectée par la couche métier (règles inter-champs,
 * cohérence avec l'état en base) que Bean Validation ne peut pas exprimer.
 */
public class ValidationException extends EscaleException {

    private final List<FieldViolation> violations;

    public ValidationException(String message) {
        this(message, List.of());
    }

    public ValidationException(String message, List<FieldViolation> violations) {
        super(CommonErrorCode.VALIDATION_FAILED, message);
        this.violations = List.copyOf(violations);
    }

    public static ValidationException ofField(String field, String message) {
        return new ValidationException(message, List.of(new FieldViolation(field, message)));
    }

    public List<FieldViolation> getViolations() {
        return violations;
    }
}
