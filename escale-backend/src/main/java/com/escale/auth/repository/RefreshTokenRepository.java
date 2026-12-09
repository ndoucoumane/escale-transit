package com.escale.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.escale.auth.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Query("""
            select t from RefreshToken t join fetch t.session s join fetch s.user
            where t.tokenHash = :tokenHash""")
    Optional<RefreshToken> findWithSessionByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Consomme le jeton de façon atomique. Deux rafraîchissements simultanés avec le même jeton :
     * le second attend le verrou de ligne, puis ne met à jour aucune ligne (renvoie 0).
     */
    @Modifying
    @Query("update RefreshToken t set t.consumedAt = :now where t.id = :id and t.consumedAt is null")
    int markConsumed(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :threshold")
    int deleteExpiredBefore(@Param("threshold") Instant threshold);
}
