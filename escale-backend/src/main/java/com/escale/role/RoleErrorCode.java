package com.escale.role;

import com.escale.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum RoleErrorCode implements ErrorCode {

    SYSTEM_ROLE_PROTECTED(HttpStatus.CONFLICT),
    ROLE_IN_USE(HttpStatus.CONFLICT);

    private final HttpStatus status;

    RoleErrorCode(HttpStatus status) {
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
