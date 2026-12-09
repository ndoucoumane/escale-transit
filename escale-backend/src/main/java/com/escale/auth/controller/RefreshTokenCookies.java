package com.escale.auth.controller;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import com.escale.security.SecurityProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Cookie du jeton de rafraîchissement : {@code HttpOnly} (inaccessible au JavaScript, donc à une XSS),
 * {@code SameSite=Strict} (jamais envoyé par un site tiers) et limité au chemin {@code /api/v1/auth}.
 */
@Component
public class RefreshTokenCookies {

    private final SecurityProperties.RefreshToken properties;
    private final Clock clock;

    public RefreshTokenCookies(SecurityProperties securityProperties, Clock clock) {
        this.properties = securityProperties.refreshToken();
        this.clock = clock;
    }

    public String name() {
        return properties.cookieName();
    }

    public ResponseCookie create(String refreshToken, Instant expiresAt) {
        return builder(refreshToken).maxAge(Duration.between(clock.instant(), expiresAt)).build();
    }

    public ResponseCookie clear() {
        return builder("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder builder(String value) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path(properties.cookiePath());
    }
}
