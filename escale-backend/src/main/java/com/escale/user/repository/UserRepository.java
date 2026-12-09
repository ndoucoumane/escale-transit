package com.escale.user.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.escale.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, UUID id);

    @Query("select r.code from UserRole ur join ur.role r where ur.user.id = :userId")
    Set<String> findRoleCodes(@Param("userId") UUID userId);

    @Query("""
            select distinct p.code from UserRole ur
            join ur.role r join r.permissions rp join rp.permission p
            where ur.user.id = :userId""")
    Set<String> findPermissionCodes(@Param("userId") UUID userId);

    @Query("""
            select count(u) from User u join u.userRoles ur
            where ur.role.code = :roleCode and u.enabled = true""")
    long countEnabledWithRole(@Param("roleCode") String roleCode);

    /**
     * Enregistre un échec de connexion de façon atomique (pas de perte de mise à jour entre tentatives
     * concurrentes). Au seuil, le compte est verrouillé jusqu'à {@code lockUntil} et le compteur repart à zéro.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update User u set
                u.lockedUntil = case when u.failedLoginAttempts + 1 >= :maxAttempts then :lockUntil else u.lockedUntil end,
                u.failedLoginAttempts = case when u.failedLoginAttempts + 1 >= :maxAttempts then 0 else u.failedLoginAttempts + 1 end
            where u.id = :userId""")
    int registerFailedLogin(@Param("userId") UUID userId, @Param("maxAttempts") int maxAttempts,
                            @Param("lockUntil") Instant lockUntil);

    @Modifying(flushAutomatically = true)
    @Query("""
            update User u set u.failedLoginAttempts = 0, u.lockedUntil = null, u.lastLoginAt = :now
            where u.id = :userId""")
    int registerSuccessfulLogin(@Param("userId") UUID userId, @Param("now") Instant now);

    /**
     * Lève un verrouillage temporaire (réactivation ou réinitialisation du mot de passe par un administrateur).
     * Le contexte de persistance est vidé après la mise à jour : relire l'utilisateur ensuite.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.failedLoginAttempts = 0, u.lockedUntil = null where u.id = :userId")
    int clearLoginLock(@Param("userId") UUID userId);
}
