package com.escale.role.dto.request;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRoleRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,49}$", message = "doit être en majuscules (A-Z, 0-9, _), 2 à 50 caractères")
        String code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 255) String description,
        @NotNull Set<@NotBlank String> permissionCodes) {
}
