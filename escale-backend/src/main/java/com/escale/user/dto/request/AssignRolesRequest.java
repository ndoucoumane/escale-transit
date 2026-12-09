package com.escale.user.dto.request;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Ensemble complet des rôles de l'utilisateur après l'opération (remplacement). */
public record AssignRolesRequest(@NotNull Set<@NotBlank String> roleCodes) {
}
