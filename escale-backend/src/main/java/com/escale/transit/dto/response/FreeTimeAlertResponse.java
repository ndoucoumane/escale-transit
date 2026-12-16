package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.FreeTimeKind;
import com.escale.transit.enums.FreeTimeStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Conteneur dont la franchise arrive à échéance ou est dépassée. */
public record FreeTimeAlertResponse(
        UUID associationId,
        UUID containerId,
        String containerNumber,
        UUID dossierId,
        String dossierNumber,
        DossierStatus dossierStatus,
        @Schema(description = "Déclaration du dossier en circuit rouge, pas encore en mainlevée") boolean redCircuit,
        FreeTimeKind kind,
        FreeTimeStatus status,
        @Schema(description = "Jours de franchise accordés pour cette période") int freeDays,
        LocalDate lastFreeDay,
        Integer daysRemaining,
        Integer daysExceeded,
        BigDecimal dailyRate,
        BigDecimal penaltyAmount) {
}
