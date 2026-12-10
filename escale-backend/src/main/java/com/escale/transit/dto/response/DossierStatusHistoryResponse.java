package com.escale.transit.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.escale.transit.enums.DossierStatus;
import com.escale.user.dto.response.UserSummaryResponse;
import io.swagger.v3.oas.annotations.media.Schema;

public record DossierStatusHistoryResponse(
        UUID id,
        @Schema(description = "Null pour l'entrée de création du dossier") DossierStatus oldStatus,
        DossierStatus newStatus,
        String reason,
        UserSummaryResponse changedBy,
        Instant changedAt) {
}
