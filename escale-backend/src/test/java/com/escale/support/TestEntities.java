package com.escale.support;

import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.escale.permission.entity.Permission;
import com.escale.role.entity.Role;
import com.escale.security.AuthenticatedUser;
import com.escale.user.entity.User;
import org.springframework.test.util.ReflectionTestUtils;

/** Entités construites hors JPA pour les tests unitaires. */
public final class TestEntities {

    public static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    private TestEntities() {
    }

    public static Permission permission(String code) {
        try {
            Constructor<Permission> constructor = Permission.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            Permission permission = constructor.newInstance();
            ReflectionTestUtils.setField(permission, "code", code);
            ReflectionTestUtils.setField(permission, "module", "IDENTITY");
            ReflectionTestUtils.setField(permission, "description", code);
            return permission;
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static Role role(String code, boolean systemRole, String... permissionCodes) {
        Role role = Role.create(code, code, null);
        ReflectionTestUtils.setField(role, "systemRole", systemRole);
        role.replacePermissions(Arrays.stream(permissionCodes).map(TestEntities::permission).toList(), null, NOW);
        return role;
    }

    public static User user(String email, Role... roles) {
        User user = User.create(email, "Prénom", "Nom", null, "{bcrypt}hash", NOW);
        user.replaceRoles(List.of(roles), null, NOW);
        return user;
    }

    public static AuthenticatedUser principal(User user, String... permissions) {
        return new AuthenticatedUser(user.getId(), UUID.randomUUID(), user.getEmail(),
                user.roleCodes(), Set.of(permissions));
    }
}
