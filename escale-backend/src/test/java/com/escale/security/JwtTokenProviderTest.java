package com.escale.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import com.escale.security.JwtTokenProvider.InvalidAccessTokenException;
import com.escale.support.MutableClock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private static final String SECRET = "un-secret-de-test-suffisamment-long-pour-hs256";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
    private final JwtTokenProvider provider = new JwtTokenProvider(properties(SECRET, "escale"), clock);

    @Test
    void issuedTokenCarriesUserAndSessionOnly() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        JwtTokenProvider.IssuedAccessToken token = provider.issue(userId, sessionId);

        assertThat(token.expiresInSeconds()).isEqualTo(900);
        assertThat(token.expiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(15)));
        JwtTokenProvider.AccessTokenClaims claims = provider.parse(token.value());
        assertThat(claims.userId()).isEqualTo(userId);
        assertThat(claims.sessionId()).isEqualTo(sessionId);
        String payload = new String(Base64.getUrlDecoder().decode(token.value().split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(payload).doesNotContain("@", "ROLE", "USER_");
    }

    @Test
    void expiredTokenIsRejectedAsExpired() {
        String token = provider.issue(UUID.randomUUID(), UUID.randomUUID()).value();
        clock.advance(Duration.ofMinutes(16));

        assertThatThrownBy(() -> provider.parse(token))
                .isInstanceOfSatisfying(InvalidAccessTokenException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(SecurityErrorCode.TOKEN_EXPIRED));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtTokenProvider other = new JwtTokenProvider(properties("un-autre-secret-tout-aussi-long-pour-hs256", "escale"), clock);
        String token = other.issue(UUID.randomUUID(), UUID.randomUUID()).value();

        assertInvalid(token);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        JwtTokenProvider other = new JwtTokenProvider(properties(SECRET, "autre-emetteur"), clock);

        assertInvalid(other.issue(UUID.randomUUID(), UUID.randomUUID()).value());
    }

    @Test
    void unsignedTokenIsRejected() {
        String unsigned = Jwts.builder().issuer("escale").subject(UUID.randomUUID().toString())
                .claim("sid", UUID.randomUUID().toString())
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .compact();

        assertInvalid(unsigned);
    }

    @Test
    void tokenWithoutSessionClaimIsRejected() {
        String token = Jwts.builder().issuer("escale").subject(UUID.randomUUID().toString())
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertInvalid(token);
    }

    @Test
    void garbageIsRejected() {
        assertInvalid("pas.un.jwt");
        assertInvalid("");
    }

    @Test
    void weakSecretPreventsStartup() {
        assertThatThrownBy(() -> properties("trop-court", "escale"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 octets");
    }

    private void assertInvalid(String token) {
        assertThatThrownBy(() -> provider.parse(token))
                .isInstanceOfSatisfying(InvalidAccessTokenException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(SecurityErrorCode.INVALID_TOKEN));
    }

    static SecurityProperties properties(String secret, String issuer) {
        return new SecurityProperties(
                new SecurityProperties.Jwt(secret, issuer, Duration.ofMinutes(15)),
                new SecurityProperties.RefreshToken(Duration.ofDays(7), Duration.ofSeconds(10), "c", "/api/v1/auth", true),
                new SecurityProperties.Login(5, Duration.ofMinutes(15)),
                new SecurityProperties.Password(12, 4));
    }
}
