package com.escale.role.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.role.entity.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(String code);

    List<Role> findByCodeIn(Collection<String> codes);

    List<Role> findAllByOrderByNameAsc();

    boolean existsByCode(String code);

    /**
     * Verrouille la ligne du rôle jusqu'à la fin de la transaction. Sert à sérialiser les opérations
     * susceptibles de retirer le dernier administrateur actif (désactivations croisées simultanées).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Role r where r.code = :code")
    Optional<Role> lockByCode(@Param("code") String code);

    @Query(value = "select exists(select 1 from user_role where role_id = :roleId)", nativeQuery = true)
    boolean isAssignedToAnyUser(@Param("roleId") UUID roleId);
}
