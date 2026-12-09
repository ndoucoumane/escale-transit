package com.escale.auth.service;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import com.escale.auth.repository.AuthSessionRepository;
import com.escale.security.AuthenticatedPrincipalLoader;
import com.escale.security.AuthenticatedUser;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vérifie à chaque requête que la session du jeton est toujours active et que l'utilisateur
 * est activé, puis charge ses rôles et permissions actuels (3 requêtes indexées).
 */
@Component
public class SessionPrincipalLoader implements AuthenticatedPrincipalLoader {

    private final AuthSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public SessionPrincipalLoader(AuthSessionRepository sessionRepository, UserRepository userRepository, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> load(UUID userId, UUID sessionId) {
        return sessionRepository.findWithUserById(sessionId)
                .filter(session -> session.getUser().getId().equals(userId))
                .filter(session -> session.isActive(clock.instant()))
                .filter(session -> session.getUser().isEnabled())
                .map(session -> {
                    User user = session.getUser();
                    return new AuthenticatedUser(user.getId(), session.getId(), user.getEmail(),
                            userRepository.findRoleCodes(userId), userRepository.findPermissionCodes(userId));
                });
    }
}
