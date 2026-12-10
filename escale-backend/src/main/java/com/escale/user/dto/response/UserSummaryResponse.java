package com.escale.user.dto.response;

import java.util.UUID;

/** Référence légère à un utilisateur, pour les ressources d'autres modules (agent affecté, auteur...). */
public record UserSummaryResponse(UUID id, String fullName, String email) {
}
