package com.escale.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(@NotBlank @Size(max = 128) String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[newPassword=***]";
    }
}
