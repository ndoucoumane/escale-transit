package com.escale.auth.service;

import java.time.Clock;

import com.escale.auth.entity.SessionRevocationReason;
import com.escale.auth.repository.AuthSessionRepository;
import com.escale.user.event.UserAccessRevokedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Révoque les sessions d'un utilisateur dans la même transaction que l'opération qui l'exige. */
@Component
public class SessionRevocationListener {

    private static final Logger log = LoggerFactory.getLogger(SessionRevocationListener.class);

    private final AuthSessionRepository sessionRepository;
    private final Clock clock;

    public SessionRevocationListener(AuthSessionRepository sessionRepository, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onUserAccessRevoked(UserAccessRevokedEvent event) {
        SessionRevocationReason reason = switch (event.cause()) {
            case USER_DISABLED -> SessionRevocationReason.USER_DISABLED;
            case PASSWORD_RESET -> SessionRevocationReason.PASSWORD_RESET;
        };
        int revoked = sessionRepository.revokeAllActive(event.userId(), reason, clock.instant());
        log.info("{} session(s) de l'utilisateur {} révoquée(s) ({})", revoked, event.userId(), reason);
    }
}
