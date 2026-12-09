package com.escale.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.escale.auth.entity.AuthSession;
import com.escale.auth.entity.SessionRevocationReason;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    @Query("select s from AuthSession s join fetch s.user where s.id = :id")
    Optional<AuthSession> findWithUserById(@Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query("""
            update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason
            where s.user.id = :userId and s.revokedAt is null""")
    int revokeAllActive(@Param("userId") UUID userId, @Param("reason") SessionRevocationReason reason,
                        @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("""
            update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason
            where s.user.id = :userId and s.revokedAt is null and s.id <> :keptSessionId""")
    int revokeAllActiveExcept(@Param("userId") UUID userId, @Param("keptSessionId") UUID keptSessionId,
                              @Param("reason") SessionRevocationReason reason, @Param("now") Instant now);
}
