package com.escale.security;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.ForbiddenException;

/**
 * Règle anti-élévation de privilèges : un utilisateur ne peut accorder, retirer ou administrer
 * que des droits qu'il détient lui-même. Exemple : un responsable autorisé à attribuer des rôles
 * ne peut pas attribuer le rôle ADMIN, ni réinitialiser le mot de passe d'un administrateur.
 */
public final class PrivilegeGuard {

    private PrivilegeGuard() {
    }

    public static void requireAll(AuthenticatedUser actor, Collection<String> permissions, String action) {
        if (!actor.hasAllPermissions(permissions)) {
            Set<String> missing = new TreeSet<>(permissions);
            missing.removeAll(actor.permissions());
            throw new ForbiddenException(CommonErrorCode.INSUFFICIENT_PRIVILEGES,
                    "%s : vous ne disposez pas des permissions suivantes : %s".formatted(action, String.join(", ", missing)));
        }
    }
}
