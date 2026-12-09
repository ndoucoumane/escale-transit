package com.escale.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Paramètres de sécurité ({@code escale.security.*}), validés au démarrage :
 * l'application refuse de démarrer avec un secret JWT absent ou trop faible.
 */
@Validated
@ConfigurationProperties(prefix = "escale.security")
public record SecurityProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull RefreshToken refreshToken,
        @Valid @NotNull Login login,
        @Valid @NotNull Password password) {

    /** Taille minimale d'une clé HMAC-SHA256 (RFC 7518 §3.2). */
    static final int MIN_SECRET_BYTES = 32;

    public SecurityProperties {
        if (jwt != null && jwt.secret() != null
                && jwt.secret().getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "escale.security.jwt.secret (JWT_SECRET) doit contenir au moins %d octets. Générez-le avec : openssl rand -base64 48"
                            .formatted(MIN_SECRET_BYTES));
        }
    }

    public record Jwt(
            @NotBlank String secret,
            @NotBlank String issuer,
            @NotNull Duration accessTokenTtl) {
    }

    public record RefreshToken(
            @NotNull Duration ttl,
            /* Délai pendant lequel la réutilisation d'un jeton tout juste consommé (onglets concurrents)
               est refusée sans révoquer la session. Au-delà, elle est traitée comme un vol de jeton. */
            @NotNull Duration reuseGracePeriod,
            @NotBlank String cookieName,
            @NotBlank String cookiePath,
            boolean cookieSecure) {
    }

    public record Login(
            @Min(1) int maxFailedAttempts,
            @NotNull Duration lockDuration) {
    }

    public record Password(
            @Min(8) int minLength,
            @Min(4) @Max(31) int bcryptStrength) {
    }
}
