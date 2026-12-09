package com.escale.auth.service;

import java.time.Instant;

import com.escale.security.JwtTokenProvider.IssuedAccessToken;

/** Résultat d'une connexion ou d'un rafraîchissement. Ne jamais journaliser. */
public record AuthenticationResult(IssuedAccessToken accessToken, String refreshToken, Instant refreshTokenExpiresAt) {

    @Override
    public String toString() {
        return "AuthenticationResult[***]";
    }
}
