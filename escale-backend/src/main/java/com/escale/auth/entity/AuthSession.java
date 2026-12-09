package com.escale.auth.entity;

import java.time.Instant;

import com.escale.common.persistence.BaseEntity;
import com.escale.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Session de connexion. Les jetons d'accès la référencent (claim {@code sid}) : la révoquer les invalide
 * immédiatement. Conservée après révocation pour l'historique des connexions.
 */
@Getter
@Entity
@Table(name = "auth_session")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthSession extends BaseEntity {

    static final int USER_AGENT_MAX_LENGTH = 255;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoked_reason", length = 30)
    private SessionRevocationReason revokedReason;

    @Column(name = "ip_address", length = 45, updatable = false)
    private String ipAddress;

    @Column(name = "user_agent", length = USER_AGENT_MAX_LENGTH, updatable = false)
    private String userAgent;

    public static AuthSession open(User user, Instant now, Instant expiresAt, String ipAddress, String userAgent) {
        AuthSession session = new AuthSession();
        session.user = user;
        session.createdAt = now;
        session.lastUsedAt = now;
        session.expiresAt = expiresAt;
        session.ipAddress = ipAddress;
        session.userAgent = userAgent != null && userAgent.length() > USER_AGENT_MAX_LENGTH
                ? userAgent.substring(0, USER_AGENT_MAX_LENGTH)
                : userAgent;
        return session;
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }

    /** Idempotent : une session déjà révoquée conserve sa première raison de révocation. */
    public void revoke(SessionRevocationReason reason, Instant now) {
        if (revokedAt == null) {
            this.revokedAt = now;
            this.revokedReason = reason;
        }
    }

    /** Expiration glissante : chaque rafraîchissement prolonge la session. */
    public void extend(Instant now, Instant newExpiresAt) {
        this.lastUsedAt = now;
        this.expiresAt = newExpiresAt;
    }
}
