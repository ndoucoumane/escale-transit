package com.escale.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.UUID;

import com.escale.auth.AuthErrorCode;
import com.escale.auth.AuthenticationFailedException;
import com.escale.auth.dto.request.ChangePasswordRequest;
import com.escale.auth.dto.request.LoginRequest;
import com.escale.auth.dto.response.CurrentUserResponse;
import com.escale.auth.entity.AuthSession;
import com.escale.auth.entity.RefreshToken;
import com.escale.auth.entity.SessionRevocationReason;
import com.escale.auth.repository.AuthSessionRepository;
import com.escale.auth.repository.RefreshTokenRepository;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.role.dto.response.RoleSummaryResponse;
import com.escale.role.mapper.RoleMapper;
import com.escale.security.AuthenticatedUser;
import com.escale.security.JwtTokenProvider;
import com.escale.security.SecurityProperties;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import com.escale.user.service.EmailNormalizer;
import com.escale.user.service.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connexion, rotation des jetons, déconnexion et changement de mot de passe.
 *
 * <p>Les méthodes qui échouent pour une raison de sécurité ne sont pas annulées
 * ({@code noRollbackFor}) : le compteur d'échecs et les révocations doivent persister.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final AuthSessionRepository sessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenGenerator refreshTokenGenerator;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final SecurityProperties properties;
    private final Clock clock;
    /** Empreinte factice comparée lorsque l'email est inconnu : temps de réponse identique (anti-énumération). */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository, AuthSessionRepository sessionRepository,
                       RefreshTokenRepository refreshTokenRepository, RefreshTokenGenerator refreshTokenGenerator,
                       JwtTokenProvider jwtTokenProvider, PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy, SecurityProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenGenerator = refreshTokenGenerator;
        this.jwtTokenProvider = jwtTokenProvider;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.properties = properties;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // ---------------------------------------------------------------- connexion

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthenticationResult login(LoginRequest request, ClientInfo client) {
        Instant now = clock.instant();
        User user = userRepository.findByEmail(EmailNormalizer.normalize(request.email())).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw invalidCredentials();
        }
        if (user.isLocked(now)) {
            log.info("Connexion refusée : compte {} verrouillé jusqu'à {}", user.getId(), user.getLockedUntil());
            throw new AuthenticationFailedException(AuthErrorCode.ACCOUNT_LOCKED,
                    "Compte temporairement verrouillé suite à plusieurs échecs de connexion. Réessayez plus tard.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            registerFailedAttempt(user, now);
            throw invalidCredentials();
        }
        // Vérifié après le mot de passe : un compte désactivé est indiscernable d'identifiants erronés.
        if (!user.isEnabled()) {
            log.info("Connexion refusée : compte {} désactivé", user.getId());
            throw invalidCredentials();
        }

        userRepository.registerSuccessfulLogin(user.getId(), now);
        Instant refreshExpiresAt = now.plus(properties.refreshToken().ttl());
        AuthSession session = sessionRepository.save(
                AuthSession.open(user, now, refreshExpiresAt, client.ipAddress(), client.userAgent()));
        log.info("Connexion de l'utilisateur {} (session {})", user.getId(), session.getId());
        return issueTokens(user, session, now, refreshExpiresAt);
    }

    // ---------------------------------------------------------------- rafraîchissement

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthenticationResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw invalidRefreshToken();
        }
        Instant now = clock.instant();
        RefreshToken token = refreshTokenRepository
                .findWithSessionByTokenHash(refreshTokenGenerator.hash(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        AuthSession session = token.getSession();

        if (!session.isActive(now)) {
            throw invalidRefreshToken();
        }
        if (token.getConsumedAt() != null) {
            handleReuse(token, session, now);
            throw invalidRefreshToken();
        }
        if (token.isExpired(now)) {
            throw invalidRefreshToken();
        }
        User user = session.getUser();
        if (!user.isEnabled()) {
            session.revoke(SessionRevocationReason.USER_DISABLED, now);
            throw invalidRefreshToken();
        }
        if (refreshTokenRepository.markConsumed(token.getId(), now) == 0) {
            // Rafraîchissement concurrent avec le même jeton (plusieurs onglets) : l'autre requête a gagné.
            throw invalidRefreshToken();
        }

        Instant refreshExpiresAt = now.plus(properties.refreshToken().ttl());
        session.extend(now, refreshExpiresAt);
        return issueTokens(user, session, now, refreshExpiresAt);
    }

    /**
     * Un jeton déjà consommé est présenté à nouveau. Au-delà du délai de grâce (requêtes concurrentes
     * légitimes), c'est le signe d'un vol : la session entière est révoquée, pour l'attaquant comme
     * pour l'utilisateur légitime, qui devra se reconnecter.
     */
    private void handleReuse(RefreshToken token, AuthSession session, Instant now) {
        Duration sinceConsumption = Duration.between(token.getConsumedAt(), now);
        if (sinceConsumption.compareTo(properties.refreshToken().reuseGracePeriod()) > 0) {
            session.revoke(SessionRevocationReason.REFRESH_TOKEN_REUSE, now);
            log.warn("Réutilisation d'un jeton de rafraîchissement : session {} de l'utilisateur {} révoquée",
                    session.getId(), session.getUser().getId());
        }
    }

    // ---------------------------------------------------------------- déconnexion

    /** Idempotent : révoque la session désignée par le jeton d'accès et/ou le jeton de rafraîchissement. */
    @Transactional
    public void logout(String rawRefreshToken, AuthenticatedUser principal) {
        Instant now = clock.instant();
        if (principal != null) {
            sessionRepository.findById(principal.sessionId())
                    .ifPresent(session -> session.revoke(SessionRevocationReason.LOGOUT, now));
        }
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.findWithSessionByTokenHash(refreshTokenGenerator.hash(rawRefreshToken))
                    .ifPresent(token -> token.getSession().revoke(SessionRevocationReason.LOGOUT, now));
        }
    }

    // ---------------------------------------------------------------- profil

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> ResourceNotFoundException.of("Utilisateur", principal.userId()));
        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.roles().stream().map(RoleMapper::toSummary)
                        .sorted(Comparator.comparing(RoleSummaryResponse::code)).toList(),
                principal.permissions().stream().sorted().toList(),
                user.getLastLoginAt(),
                user.getPasswordChangedAt());
    }

    /**
     * Change le mot de passe de l'utilisateur connecté. Les autres sessions sont révoquées ;
     * la session courante reste ouverte. Un mot de passe actuel erroné compte comme un échec de connexion.
     */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public void changePassword(AuthenticatedUser principal, ChangePasswordRequest request) {
        Instant now = clock.instant();
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> ResourceNotFoundException.of("Utilisateur", principal.userId()));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            registerFailedAttempt(user, now);
            throw new AuthenticationFailedException(AuthErrorCode.INVALID_CURRENT_PASSWORD,
                    "Le mot de passe actuel est incorrect.");
        }
        passwordPolicy.validate(request.newPassword(), user.getEmail(), "newPassword");
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw ValidationException.ofField("newPassword", "Le nouveau mot de passe doit être différent de l'actuel.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()), now);
        int revoked = sessionRepository.revokeAllActiveExcept(user.getId(), principal.sessionId(),
                SessionRevocationReason.PASSWORD_CHANGED, now);
        log.info("Mot de passe changé par l'utilisateur {} ({} autre(s) session(s) révoquée(s))", user.getId(), revoked);
    }

    // ---------------------------------------------------------------- outils

    private AuthenticationResult issueTokens(User user, AuthSession session, Instant now, Instant refreshExpiresAt) {
        String rawRefreshToken = refreshTokenGenerator.generate();
        refreshTokenRepository.save(RefreshToken.issue(session, refreshTokenGenerator.hash(rawRefreshToken),
                now, refreshExpiresAt));
        return new AuthenticationResult(jwtTokenProvider.issue(user.getId(), session.getId()),
                rawRefreshToken, refreshExpiresAt);
    }

    private void registerFailedAttempt(User user, Instant now) {
        SecurityProperties.Login login = properties.login();
        userRepository.registerFailedLogin(user.getId(), login.maxFailedAttempts(), now.plus(login.lockDuration()));
        log.info("Échec d'authentification pour l'utilisateur {}", user.getId());
    }

    private static AuthenticationFailedException invalidCredentials() {
        return new AuthenticationFailedException(AuthErrorCode.INVALID_CREDENTIALS, "Email ou mot de passe incorrect.");
    }

    private static AuthenticationFailedException invalidRefreshToken() {
        return new AuthenticationFailedException(AuthErrorCode.INVALID_REFRESH_TOKEN,
                "Session expirée ou invalide. Veuillez vous reconnecter.");
    }
}
