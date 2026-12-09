package com.escale.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

/**
 * Émission et vérification des jetons d'accès JWT (HS256).
 *
 * <p>Le jeton ne transporte que l'identité ({@code sub} = utilisateur, {@code sid} = session) :
 * aucune donnée personnelle ni autorisation, celles-ci étant relues en base à chaque requête.
 */
@Component
public class JwtTokenProvider {

    static final String SESSION_CLAIM = "sid";
    private static final long ALLOWED_CLOCK_SKEW_SECONDS = 30;

    private final SecretKey signingKey;
    private final String issuer;
    private final SecurityProperties.Jwt properties;
    private final Clock clock;
    private final JwtParser parser;

    public JwtTokenProvider(SecurityProperties securityProperties, Clock clock) {
        this.properties = securityProperties.jwt();
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.issuer = properties.issuer();
        this.clock = clock;
        this.parser = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .clockSkewSeconds(ALLOWED_CLOCK_SKEW_SECONDS)
                .build();
    }

    public IssuedAccessToken issue(UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(userId.toString())
                .claim(SESSION_CLAIM, sessionId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
        return new IssuedAccessToken(token, expiresAt, properties.accessTokenTtl().toSeconds());
    }

    /**
     * Vérifie la signature, l'émetteur et l'expiration. {@code parseSignedClaims} refuse tout jeton
     * non signé ({@code alg: none}) ou signé avec un autre algorithme.
     */
    public AccessTokenClaims parse(String token) {
        try {
            Claims claims = parser.parseSignedClaims(token).getPayload();
            return new AccessTokenClaims(
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.get(SESSION_CLAIM, String.class)));
        } catch (ExpiredJwtException ex) {
            throw new InvalidAccessTokenException(SecurityErrorCode.TOKEN_EXPIRED, ex);
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
            throw new InvalidAccessTokenException(SecurityErrorCode.INVALID_TOKEN, ex);
        }
    }

    public record IssuedAccessToken(String value, Instant expiresAt, long expiresInSeconds) {

        @Override
        public String toString() {
            return "IssuedAccessToken[value=***, expiresAt=%s]".formatted(expiresAt);
        }
    }

    public record AccessTokenClaims(UUID userId, UUID sessionId) {
    }

    public static class InvalidAccessTokenException extends RuntimeException {

        private final SecurityErrorCode reason;

        InvalidAccessTokenException(SecurityErrorCode reason, Throwable cause) {
            super(reason.code(), cause);
            this.reason = reason;
        }

        public SecurityErrorCode reason() {
            return reason;
        }
    }
}
