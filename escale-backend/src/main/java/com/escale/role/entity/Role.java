package com.escale.role.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.escale.common.persistence.AuditableEntity;
import com.escale.permission.entity.Permission;
import com.escale.role.RoleCodes;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Rôle regroupant des permissions. Son code est immuable : il peut être référencé par le code
 * applicatif (ex. {@link RoleCodes#ADMIN}). Les rôles système ne peuvent pas être supprimés.
 */
@Getter
@Entity
@Table(name = "role")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Role extends AuditableEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "system_role", nullable = false, updatable = false)
    private boolean systemRole;

    @OneToMany(mappedBy = "role", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<RolePermission> permissions = new HashSet<>();

    public static Role create(String code, String name, String description) {
        Role role = new Role();
        role.code = code;
        role.name = name;
        role.description = description;
        role.systemRole = false;
        return role;
    }

    public void rename(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public boolean isAdmin() {
        return RoleCodes.ADMIN.equals(code);
    }

    public Set<String> permissionCodes() {
        return permissions.stream().map(rp -> rp.getPermission().getCode()).collect(Collectors.toSet());
    }

    /** Remplace l'ensemble des permissions en conservant la trace des attributions inchangées. */
    public void replacePermissions(Collection<Permission> target, UUID grantedBy, Instant now) {
        Set<UUID> targetIds = target.stream().map(Permission::getId).collect(Collectors.toSet());
        permissions.removeIf(rp -> !targetIds.contains(rp.getPermission().getId()));
        Set<UUID> currentIds = permissions.stream().map(rp -> rp.getPermission().getId()).collect(Collectors.toSet());
        target.stream()
                .filter(permission -> !currentIds.contains(permission.getId()))
                .forEach(permission -> permissions.add(new RolePermission(this, permission, grantedBy, now)));
    }
}
