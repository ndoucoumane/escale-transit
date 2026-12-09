package com.escale.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Utilisateur authentifié pour la requête courante. Ses rôles et permissions sont relus en base
 * à chaque requête : un retrait de droit ou une désactivation s'applique immédiatement.
 *
 * <p>Autorités Spring Security : chaque permission (ex. {@code USER_READ}) et chaque rôle
 * préfixé {@code ROLE_} (ex. {@code ROLE_ADMIN}).
 */
public record AuthenticatedUser(UUID userId, UUID sessionId, String email, Set<String> roles,
                                Set<String> permissions) {

    public AuthenticatedUser {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public boolean hasAllPermissions(Collection<String> required) {
        return permissions.containsAll(required);
    }

    public Collection<GrantedAuthority> authorities() {
        List<GrantedAuthority> authorities = new ArrayList<>(roles.size() + permissions.size());
        permissions.forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission)));
        roles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        return authorities;
    }
}
