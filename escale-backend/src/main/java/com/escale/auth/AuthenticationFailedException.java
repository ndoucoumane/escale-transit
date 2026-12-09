package com.escale.auth;

import com.escale.common.exception.EscaleException;

/**
 * Échec d'authentification. Les services l'excluent du rollback afin que les effets de bord de
 * sécurité (compteur d'échecs, révocation de session sur vol de jeton) soient bien enregistrés.
 */
public class AuthenticationFailedException extends EscaleException {

    public AuthenticationFailedException(AuthErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
