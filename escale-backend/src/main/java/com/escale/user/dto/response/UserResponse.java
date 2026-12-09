package com.escale.user.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.escale.role.dto.response.RoleSummaryResponse;
import io.swagger.v3.oas.annotations.media.Schema;

public record UserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        boolean enabled,
        @Schema(description = "Compte temporairement verrouillé après trop d'échecs de connexion")
        boolean locked,
        Instant lockedUntil,
        Instant lastLoginAt,
        Instant passwordChangedAt,
        List<RoleSummaryResponse> roles,
        Instant createdAt,
        Instant updatedAt) {
}
