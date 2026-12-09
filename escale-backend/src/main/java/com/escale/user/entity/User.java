package com.escale.user.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.escale.common.persistence.AuditableEntity;
import com.escale.role.entity.Role;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Utilisateur de la plateforme. L'email (normalisé en minuscules) sert d'identifiant de connexion.
 *
 * <p>Les compteurs de connexion ({@code failedLoginAttempts}, {@code lockedUntil}, {@code lastLoginAt})
 * sont mis à jour par des requêtes dédiées et atomiques ({@code UserRepository}), et non via l'entité :
 * une connexion ne doit ni incrémenter la version optimiste ni apparaître comme une modification du profil.
 */
@Getter
@Entity
@Table(name = "app_user")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends AuditableEntity {

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "failed_login_attempts", nullable = false, updatable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until", updatable = false)
    private Instant lockedUntil;

    @Column(name = "last_login_at", updatable = false)
    private Instant lastLoginAt;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<UserRole> userRoles = new HashSet<>();

    public static User create(String email, String firstName, String lastName, String phone,
                              String passwordHash, Instant now) {
        User user = new User();
        user.email = email;
        user.firstName = firstName;
        user.lastName = lastName;
        user.phone = phone;
        user.passwordHash = passwordHash;
        user.enabled = true;
        user.passwordChangedAt = now;
        return user;
    }

    public void updateProfile(String email, String firstName, String lastName, String phone) {
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
    }

    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = newPasswordHash;
        this.passwordChangedAt = now;
    }

    public void enable() {
        this.enabled = true;
    }

    public void disable() {
        this.enabled = false;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public Set<String> roleCodes() {
        return userRoles.stream().map(ur -> ur.getRole().getCode()).collect(Collectors.toSet());
    }

    public Set<Role> roles() {
        return userRoles.stream().map(UserRole::getRole).collect(Collectors.toSet());
    }

    public boolean hasRole(String roleCode) {
        return roleCodes().contains(roleCode);
    }

    /** Remplace les rôles ; les attributions conservées gardent leur date et leur auteur d'origine. */
    public void replaceRoles(Collection<Role> target, UUID assignedBy, Instant now) {
        Set<UUID> targetIds = target.stream().map(Role::getId).collect(Collectors.toSet());
        userRoles.removeIf(ur -> !targetIds.contains(ur.getRole().getId()));
        Set<UUID> currentIds = userRoles.stream().map(ur -> ur.getRole().getId()).collect(Collectors.toSet());
        target.stream()
                .filter(role -> !currentIds.contains(role.getId()))
                .forEach(role -> userRoles.add(new UserRole(this, role, assignedBy, now)));
    }
}
