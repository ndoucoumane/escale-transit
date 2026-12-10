package com.escale.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;

import com.escale.auth.dto.request.ChangePasswordRequest;
import com.escale.auth.dto.request.LoginRequest;
import com.escale.auth.dto.response.AuthTokenResponse;
import com.escale.auth.service.AuthenticationResult;
import com.escale.user.bootstrap.BootstrapAdminProperties;
import com.escale.user.dto.request.CreateUserRequest;
import com.escale.user.dto.request.ResetPasswordRequest;
import org.junit.jupiter.api.Test;

/**
 * Les objets porteurs de secrets ne doivent jamais les exposer via {@code toString()} :
 * un simple log de l'objet suffirait sinon à faire fuiter un mot de passe ou un jeton.
 */
class SensitiveDataMaskingTest {

    private static final String SECRET = "Secret-Tres-Confidentiel-42";

    @Test
    void credentialsAreMasked() {
        assertThat(new LoginRequest("a@escale.sn", SECRET).toString()).doesNotContain(SECRET).contains("a@escale.sn");
        assertThat(new ChangePasswordRequest(SECRET, SECRET + "2").toString()).doesNotContain(SECRET);
        assertThat(new CreateUserRequest("a@escale.sn", "A", "B", null, SECRET, Set.of()).toString()).doesNotContain(SECRET);
        assertThat(new ResetPasswordRequest(SECRET).toString()).doesNotContain(SECRET);
        assertThat(new BootstrapAdminProperties("admin@escale.sn", SECRET, "A", "B").toString()).doesNotContain(SECRET);
    }

    @Test
    void tokensAreMasked() {
        Instant now = Instant.now();
        var accessToken = new JwtTokenProvider.IssuedAccessToken(SECRET, now, 900);
        assertThat(accessToken.toString()).doesNotContain(SECRET);
        assertThat(AuthTokenResponse.bearer(SECRET, 900, now).toString()).doesNotContain(SECRET);
        assertThat(new AuthenticationResult(accessToken, SECRET, now).toString()).doesNotContain(SECRET);
    }
}
