package com.escale.auth.dto.response;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Jeton d'accès. Le jeton de rafraîchissement est transmis dans un cookie HttpOnly, jamais dans le corps.")
public record AuthTokenResponse(
        String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Durée de validité du jeton d'accès, en secondes") long expiresIn,
        Instant expiresAt) {

    @Override
    public String toString() {
        return "AuthTokenResponse[accessToken=***, expiresAt=%s]".formatted(expiresAt);
    }

    public static AuthTokenResponse bearer(String accessToken, long expiresIn, Instant expiresAt) {
        return new AuthTokenResponse(accessToken, "Bearer", expiresIn, expiresAt);
    }
}
