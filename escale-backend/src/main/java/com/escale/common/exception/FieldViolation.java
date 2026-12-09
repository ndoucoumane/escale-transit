package com.escale.common.exception;

/** Erreur de validation portant sur un champ (ou un paramètre) de la requête. */
public record FieldViolation(String field, String message) {
}
