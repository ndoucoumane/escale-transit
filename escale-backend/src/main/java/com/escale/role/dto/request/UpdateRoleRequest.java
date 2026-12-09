package com.escale.role.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Le code d'un rôle est immuable ; seuls le libellé et la description sont modifiables. */
public record UpdateRoleRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 255) String description) {
}
