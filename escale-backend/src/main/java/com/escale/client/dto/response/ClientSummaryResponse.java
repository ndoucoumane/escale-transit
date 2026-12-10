package com.escale.client.dto.response;

import java.util.UUID;

import com.escale.client.enums.ClientStatus;

/** Référence légère à un client, pour les ressources d'autres modules (dossiers...). */
public record ClientSummaryResponse(UUID id, String code, String companyName, ClientStatus status) {
}
