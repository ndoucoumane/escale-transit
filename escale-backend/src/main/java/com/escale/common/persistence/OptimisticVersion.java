package com.escale.common.persistence;

import java.util.Objects;

import com.escale.common.exception.ConcurrentModificationException;

/**
 * Verrouillage optimiste « de bout en bout » : le client renvoie la version qu'il a lue ;
 * si elle ne correspond plus, quelqu'un a modifié la ressource entre-temps et on refuse
 * d'écraser silencieusement ses changements. {@code @Version} protège en complément
 * contre les transactions concurrentes côté serveur.
 */
public final class OptimisticVersion {

    private OptimisticVersion() {
    }

    public static void check(AuditableEntity entity, Long expectedVersion, String resourceName) {
        if (!Objects.equals(entity.getVersion(), expectedVersion)) {
            throw new ConcurrentModificationException(
                    "%s a été modifié par un autre utilisateur depuis votre lecture. Rechargez-le puis réessayez."
                            .formatted(resourceName));
        }
    }
}
