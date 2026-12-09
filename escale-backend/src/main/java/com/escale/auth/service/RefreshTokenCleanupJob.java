package com.escale.auth.service;

import java.time.Clock;

import com.escale.auth.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purge quotidienne des jetons de rafraîchissement expirés, devenus inutiles.
 * Les sessions sont conservées (historique des connexions).
 */
@Component
public class RefreshTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public RefreshTokenCleanupJob(RefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Scheduled(cron = "${escale.security.refresh-token.cleanup-cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public void purgeExpiredTokens() {
        int deleted = refreshTokenRepository.deleteExpiredBefore(clock.instant());
        if (deleted > 0) {
            log.info("{} jeton(s) de rafraîchissement expiré(s) purgé(s)", deleted);
        }
    }
}
