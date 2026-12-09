package com.escale.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;

import com.escale.support.AbstractIntegrationTest;
import com.escale.support.AuthTestClient.Tokens;
import com.escale.user.entity.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class AuthIntegrationTest extends AbstractIntegrationTest {

    private static final String WRONG_PASSWORD = "Mauvais-Mot-De-Passe-1";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ---------------------------------------------------------------- connexion

    @Test
    void loginReturnsAccessTokenAndHardenedRefreshCookie() throws Exception {
        data.user("admin@escale.test", "ADMIN");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", "  Admin@Escale.TEST ", "password", "Escale-Test-2026!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth", "Secure");
        assertThat(jdbcTemplate.queryForObject("select count(*) from auth_session", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select token_hash from refresh_token", String.class))
                .as("seule l'empreinte du jeton est stockée")
                .isNotEqualTo(result.getResponse().getCookie("escale_refresh_token").getValue())
                .hasSize(64);
    }

    @Test
    void meReturnsProfileRolesAndEffectivePermissions() throws Exception {
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        Tokens tokens = auth.login(mockMvc, "manager@escale.test");

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, tokens.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("manager@escale.test"))
                .andExpect(jsonPath("$.data.roles[0].code").value("TRANSIT_MANAGER"))
                .andExpect(jsonPath("$.data.permissions").value(hasItem("USER_READ")))
                .andExpect(jsonPath("$.data.permissions").value(not(hasItem("USER_CREATE"))))
                .andExpect(jsonPath("$.data.lastLoginAt").exists())
                .andExpect(content().string(not(containsString("passwordHash"))));
    }

    @Test
    void unknownEmailWrongPasswordAndDisabledAccountAreIndistinguishable() throws Exception {
        User disabled = data.user("disabled@escale.test", "ADMIN");
        data.user("agent@escale.test", "TRANSIT_AGENT");
        data.disable(disabled.getId());

        for (Map<String, String> credentials : new Map[] {
                Map.of("email", "nobody@escale.test", "password", WRONG_PASSWORD),
                Map.of("email", "agent@escale.test", "password", WRONG_PASSWORD),
                Map.of("email", "disabled@escale.test", "password", "Escale-Test-2026!")}) {
            mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(auth.json(credentials)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                    .andExpect(jsonPath("$.detail").value("Email ou mot de passe incorrect."));
        }
    }

    @Test
    void accountIsLockedAfterRepeatedFailuresThenUnlockedByTimeOrAdmin() throws Exception {
        User admin = data.user("admin@escale.test", "ADMIN");
        User agent = data.user("agent@escale.test", "TRANSIT_AGENT");
        for (int attempt = 0; attempt < 5; attempt++) {
            login("agent@escale.test", WRONG_PASSWORD).andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }

        // Même avec le bon mot de passe : verrouillé.
        login("agent@escale.test", "Escale-Test-2026!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_LOCKED"));

        // Déverrouillage par un administrateur.
        Tokens adminTokens = auth.login(mockMvc, "admin@escale.test");
        mockMvc.perform(patch("/api/v1/users/{id}/enable", agent.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminTokens.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.locked").value(false));
        login("agent@escale.test", "Escale-Test-2026!").andExpect(status().isOk());

        // Expiration naturelle du verrouillage.
        for (int attempt = 0; attempt < 5; attempt++) {
            login("agent@escale.test", WRONG_PASSWORD);
        }
        login("agent@escale.test", "Escale-Test-2026!").andExpect(jsonPath("$.errorCode").value("ACCOUNT_LOCKED"));
        clock.advance(Duration.ofMinutes(16));
        login("agent@escale.test", "Escale-Test-2026!").andExpect(status().isOk());
        assertThat(admin).isNotNull();
    }

    @Test
    void invalidLoginPayloadReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
    }

    // ---------------------------------------------------------------- jetons d'accès

    @Test
    void protectedEndpointRequiresValidToken() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens tokens = auth.login(mockMvc, "agent@escale.test");

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        String tampered = tokens.accessToken().substring(0, tokens.accessToken().length() - 2) + "xx";
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));

        clock.advance(Duration.ofMinutes(16));
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, tokens.bearer()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_EXPIRED"));
    }

    // ---------------------------------------------------------------- rafraîchissement

    @Test
    void refreshRotatesTokenAndOldTokenCannotBeReplayed() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens initial = auth.login(mockMvc, "agent@escale.test");

        clock.advance(Duration.ofMinutes(20));
        Tokens refreshed = refresh(initial.refreshCookie());
        assertThat(refreshed.refreshCookie().getValue()).isNotEqualTo(initial.refreshCookie().getValue());
        me(refreshed).andExpect(status().isOk());

        // Rejeu de l'ancien jeton après le délai de grâce : vol présumé, la session entière est révoquée.
        clock.advance(Duration.ofSeconds(30));
        refreshRequest(initial.refreshCookie())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REFRESH_TOKEN"));
        me(refreshed)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("SESSION_REVOKED"));
        refreshRequest(refreshed.refreshCookie()).andExpect(status().isUnauthorized());
        assertThat(jdbcTemplate.queryForObject("select revoked_reason from auth_session", String.class))
                .isEqualTo("REFRESH_TOKEN_REUSE");
    }

    @Test
    void replayWithinGracePeriodIsRejectedWithoutKillingTheSession() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens initial = auth.login(mockMvc, "agent@escale.test");
        Tokens refreshed = refresh(initial.refreshCookie());

        refreshRequest(initial.refreshCookie()).andExpect(status().isUnauthorized());

        refresh(refreshed.refreshCookie());
    }

    @Test
    void refreshWithoutCookieOrWithExpiredSessionFails() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens tokens = auth.login(mockMvc, "agent@escale.test");

        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REFRESH_TOKEN"));

        clock.advance(Duration.ofDays(8));
        refreshRequest(tokens.refreshCookie()).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- déconnexion / révocation

    @Test
    void logoutRevokesSessionImmediately() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens tokens = auth.login(mockMvc, "agent@escale.test");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer())
                        .cookie(tokens.refreshCookie()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        me(tokens).andExpect(jsonPath("$.errorCode").value("SESSION_REVOKED"));
        refreshRequest(tokens.refreshCookie()).andExpect(status().isUnauthorized());

        // Idempotent, y compris sans aucun jeton.
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isOk());
    }

    @Test
    void disablingUserRevokesExistingSessions() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        User agent = data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens adminTokens = auth.login(mockMvc, "admin@escale.test");
        Tokens agentTokens = auth.login(mockMvc, "agent@escale.test");

        mockMvc.perform(patch("/api/v1/users/{id}/disable", agent.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminTokens.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        me(agentTokens).andExpect(jsonPath("$.errorCode").value("SESSION_REVOKED"));
        refreshRequest(agentTokens.refreshCookie()).andExpect(status().isUnauthorized());
        login("agent@escale.test", "Escale-Test-2026!").andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    // ---------------------------------------------------------------- mots de passe

    @Test
    void changePasswordKeepsCurrentSessionAndRevokesOthers() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens laptop = auth.login(mockMvc, "agent@escale.test");
        Tokens phone = auth.login(mockMvc, "agent@escale.test");

        mockMvc.perform(post("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, laptop.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("currentPassword", WRONG_PASSWORD, "newPassword", "Nouveau-Secret-2026"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CURRENT_PASSWORD"));

        mockMvc.perform(post("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, laptop.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("currentPassword", "Escale-Test-2026!", "newPassword", "court"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));

        mockMvc.perform(post("/api/v1/auth/change-password").header(HttpHeaders.AUTHORIZATION, laptop.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("currentPassword", "Escale-Test-2026!", "newPassword", "Nouveau-Secret-2026"))))
                .andExpect(status().isOk());

        me(laptop).andExpect(status().isOk());
        me(phone).andExpect(jsonPath("$.errorCode").value("SESSION_REVOKED"));
        login("agent@escale.test", "Escale-Test-2026!").andExpect(status().isUnauthorized());
        login("agent@escale.test", "Nouveau-Secret-2026").andExpect(status().isOk());
    }

    @Test
    void adminPasswordResetRevokesTargetSessions() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        User agent = data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens adminTokens = auth.login(mockMvc, "admin@escale.test");
        Tokens agentTokens = auth.login(mockMvc, "agent@escale.test");

        mockMvc.perform(put("/api/v1/users/{id}/password", agent.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminTokens.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("newPassword", "Reinitialise-2026!"))))
                .andExpect(status().isOk());

        me(agentTokens).andExpect(jsonPath("$.errorCode").value("SESSION_REVOKED"));
        login("agent@escale.test", "Reinitialise-2026!").andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- outils

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(auth.json(Map.of("email", email, "password", password))));
    }

    private ResultActions me(Tokens tokens) throws Exception {
        return mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, tokens.bearer()));
    }

    private ResultActions refreshRequest(Cookie cookie) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie));
    }

    private Tokens refresh(Cookie cookie) throws Exception {
        return auth.tokensFrom(refreshRequest(cookie).andExpect(status().isOk()).andReturn());
    }
}
