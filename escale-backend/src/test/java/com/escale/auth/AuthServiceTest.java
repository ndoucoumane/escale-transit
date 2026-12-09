package com.escale.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import com.escale.auth.dto.request.ChangePasswordRequest;
import com.escale.auth.dto.request.LoginRequest;
import com.escale.auth.entity.AuthSession;
import com.escale.auth.entity.RefreshToken;
import com.escale.auth.entity.SessionRevocationReason;
import com.escale.auth.repository.AuthSessionRepository;
import com.escale.auth.repository.RefreshTokenRepository;
import com.escale.auth.service.AuthService;
import com.escale.auth.service.AuthenticationResult;
import com.escale.auth.service.ClientInfo;
import com.escale.auth.service.RefreshTokenGenerator;
import com.escale.common.exception.ValidationException;
import com.escale.security.AuthenticatedUser;
import com.escale.security.JwtTokenProvider;
import com.escale.security.SecurityProperties;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import com.escale.user.service.PasswordPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AuthServiceTest {

    private static final String PASSWORD = "Escale-Test-2026!";
    private static final ClientInfo CLIENT = new ClientInfo("10.0.0.1", "JUnit");

    private final MutableClock clock = new MutableClock(TestEntities.NOW);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AuthSessionRepository sessionRepository = mock(AuthSessionRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final RefreshTokenGenerator tokenGenerator = new RefreshTokenGenerator();
    private final SecurityProperties properties = new SecurityProperties(
            new SecurityProperties.Jwt("un-secret-de-test-suffisamment-long-pour-hs256", "escale", Duration.ofMinutes(15)),
            new SecurityProperties.RefreshToken(Duration.ofDays(7), Duration.ofSeconds(10), "c", "/api/v1/auth", true),
            new SecurityProperties.Login(5, Duration.ofMinutes(15)),
            new SecurityProperties.Password(12, 4));

    private AuthService service;
    private User user;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}dummy");
        service = new AuthService(userRepository, sessionRepository, refreshTokenRepository, tokenGenerator,
                new JwtTokenProvider(properties, clock), passwordEncoder, new PasswordPolicy(properties), properties, clock);
        user = TestEntities.user("agent@escale.test");
        when(sessionRepository.save(any(AuthSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ---------------------------------------------------------------- connexion

    @Test
    void successfulLoginOpensSessionAndResetsFailureCounter() {
        when(userRepository.findByEmail("agent@escale.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).thenReturn(true);

        AuthenticationResult result = service.login(new LoginRequest(" Agent@Escale.test ", PASSWORD), CLIENT);

        assertThat(result.accessToken().value()).isNotBlank();
        assertThat(result.refreshToken()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(result.refreshTokenExpiresAt()).isEqualTo(TestEntities.NOW.plus(Duration.ofDays(7)));
        verify(userRepository).registerSuccessfulLogin(user.getId(), TestEntities.NOW);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void unknownEmailStillSpendsTimeHashingThenFails() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("x@escale.test", PASSWORD), CLIENT))
                .isInstanceOf(AuthenticationFailedException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
        verify(passwordEncoder).matches(PASSWORD, "{bcrypt}dummy");
    }

    @Test
    void wrongPasswordRegistersFailedAttempt() {
        when(userRepository.findByEmail("agent@escale.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("agent@escale.test", "faux"), CLIENT))
                .extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
        verify(userRepository).registerFailedLogin(user.getId(), 5, TestEntities.NOW.plus(Duration.ofMinutes(15)));
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void lockedAccountIsRejectedWithoutCheckingPassword() {
        ReflectionTestUtils.setField(user, "lockedUntil", TestEntities.NOW.plusSeconds(60));
        when(userRepository.findByEmail("agent@escale.test")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(new LoginRequest("agent@escale.test", PASSWORD), CLIENT))
                .extracting("errorCode").isEqualTo(AuthErrorCode.ACCOUNT_LOCKED);
        verify(passwordEncoder, never()).matches(PASSWORD, user.getPasswordHash());
    }

    @Test
    void disabledAccountWithCorrectPasswordLooksLikeWrongCredentials() {
        user.disable();
        when(userRepository.findByEmail("agent@escale.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).thenReturn(true);

        assertThatThrownBy(() -> service.login(new LoginRequest("agent@escale.test", PASSWORD), CLIENT))
                .extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
        verify(sessionRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- rafraîchissement

    @Test
    void refreshConsumesTokenAndExtendsSession() {
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        RefreshToken token = givenStoredToken("raw-token", session);
        when(refreshTokenRepository.markConsumed(token.getId(), TestEntities.NOW.plusSeconds(3600))).thenReturn(1);
        clock.advance(Duration.ofHours(1));

        AuthenticationResult result = service.refresh("raw-token");

        assertThat(result.refreshToken()).isNotEqualTo("raw-token");
        assertThat(session.getExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(7)));
    }

    @Test
    void reuseAfterGracePeriodRevokesWholeSession() {
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        RefreshToken token = givenStoredToken("raw-token", session);
        ReflectionTestUtils.setField(token, "consumedAt", TestEntities.NOW);
        clock.advance(Duration.ofSeconds(11));

        assertThatThrownBy(() -> service.refresh("raw-token")).extracting("errorCode")
                .isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
        assertThat(session.getRevokedReason()).isEqualTo(SessionRevocationReason.REFRESH_TOKEN_REUSE);
    }

    @Test
    void reuseWithinGracePeriodIsRejectedButSessionSurvives() {
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        RefreshToken token = givenStoredToken("raw-token", session);
        ReflectionTestUtils.setField(token, "consumedAt", TestEntities.NOW);
        clock.advance(Duration.ofSeconds(2));

        assertThatThrownBy(() -> service.refresh("raw-token")).isInstanceOf(AuthenticationFailedException.class);
        assertThat(session.isActive(clock.instant())).isTrue();
    }

    @Test
    void lostConcurrentRotationIsRejectedWithoutRevocation() {
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        RefreshToken token = givenStoredToken("raw-token", session);
        when(refreshTokenRepository.markConsumed(eq(token.getId()), any())).thenReturn(0);

        assertThatThrownBy(() -> service.refresh("raw-token")).isInstanceOf(AuthenticationFailedException.class);
        assertThat(session.isActive(clock.instant())).isTrue();
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refreshForDisabledUserRevokesSession() {
        user.disable();
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        givenStoredToken("raw-token", session);

        assertThatThrownBy(() -> service.refresh("raw-token")).isInstanceOf(AuthenticationFailedException.class);
        assertThat(session.getRevokedReason()).isEqualTo(SessionRevocationReason.USER_DISABLED);
    }

    @Test
    void unknownOrMissingRefreshTokenIsRejected() {
        when(refreshTokenRepository.findWithSessionByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh("inconnu")).isInstanceOf(AuthenticationFailedException.class);
        assertThatThrownBy(() -> service.refresh(null)).isInstanceOf(AuthenticationFailedException.class);
    }

    // ---------------------------------------------------------------- mot de passe

    @Test
    void wrongCurrentPasswordCountsAsFailedAttempt() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);
        AuthenticatedUser principal = TestEntities.principal(user);

        assertThatThrownBy(() -> service.changePassword(principal, new ChangePasswordRequest("faux", "Nouveau-Secret-2026")))
                .extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_CURRENT_PASSWORD);
        verify(userRepository).registerFailedLogin(eq(user.getId()), eq(5), any());
    }

    @Test
    void newPasswordMustDifferFromCurrent() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

        assertThatThrownBy(() -> service.changePassword(TestEntities.principal(user),
                new ChangePasswordRequest(PASSWORD, PASSWORD))).isInstanceOf(ValidationException.class);
    }

    @Test
    void changePasswordRevokesOtherSessionsOnly() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).thenReturn(true);
        when(passwordEncoder.encode("Nouveau-Secret-2026")).thenReturn("{bcrypt}new");
        AuthenticatedUser principal = TestEntities.principal(user);

        service.changePassword(principal, new ChangePasswordRequest(PASSWORD, "Nouveau-Secret-2026"));

        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}new");
        verify(sessionRepository).revokeAllActiveExcept(user.getId(), principal.sessionId(),
                SessionRevocationReason.PASSWORD_CHANGED, TestEntities.NOW);
    }

    @Test
    void logoutRevokesSessionOfAccessToken() {
        AuthSession session = AuthSession.open(user, TestEntities.NOW, TestEntities.NOW.plus(Duration.ofDays(7)), null, null);
        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), session.getId(), user.getEmail(),
                Set.of(), Set.of());
        when(sessionRepository.findById(session.getId())).thenReturn(Optional.of(session));

        service.logout(null, principal);

        assertThat(session.getRevokedReason()).isEqualTo(SessionRevocationReason.LOGOUT);
    }

    private RefreshToken givenStoredToken(String raw, AuthSession session) {
        RefreshToken token = RefreshToken.issue(session, tokenGenerator.hash(raw), TestEntities.NOW,
                TestEntities.NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findWithSessionByTokenHash(tokenGenerator.hash(raw))).thenReturn(Optional.of(token));
        return token;
    }
}
