package com.escale.auth.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.escale.role.dto.response.RoleSummaryResponse;

/** Profil de l'utilisateur connecté et ses permissions effectives (pour adapter l'interface). */
public record CurrentUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        List<RoleSummaryResponse> roles,
        List<String> permissions,
        Instant lastLoginAt,
        Instant passwordChangedAt) {
}
