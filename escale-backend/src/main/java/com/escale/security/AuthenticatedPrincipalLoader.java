package com.escale.security;

import java.util.Optional;
import java.util.UUID;

/**
 * Reconstitue l'utilisateur authentifié à partir des claims d'un jeton d'accès valide.
 * Implémenté par le module d'authentification ; le module sécurité n'en dépend donc pas.
 *
 * @return vide si la session est révoquée ou expirée, ou si l'utilisateur est désactivé
 */
public interface AuthenticatedPrincipalLoader {

    Optional<AuthenticatedUser> load(UUID userId, UUID sessionId);
}
