package com.escale.role.dto.request;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReplaceRolePermissionsRequest(@NotNull Set<@NotBlank String> permissionCodes) {
}
