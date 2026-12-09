package com.escale.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Code d'erreur stable exposé aux clients de l'API.
 * Chaque module métier peut définir sa propre énumération implémentant cette interface
 * (ex. {@code TransitErrorCode.INVALID_STATUS_TRANSITION}) sans modifier le module commun.
 */
public interface ErrorCode {

    /** Identifiant stable, en majuscules, utilisable par le frontend. */
    String code();

    HttpStatus status();
}
