package com.escale.user;

import com.escale.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum UserErrorCode implements ErrorCode {

    /** Action interdite sur son propre compte (désactivation, rôles, réinitialisation administrative). */
    SELF_MODIFICATION_FORBIDDEN(HttpStatus.FORBIDDEN),
    /** L'opération laisserait la plateforme sans administrateur actif. */
    LAST_ACTIVE_ADMIN(HttpStatus.CONFLICT);

    private final HttpStatus status;

    UserErrorCode(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
