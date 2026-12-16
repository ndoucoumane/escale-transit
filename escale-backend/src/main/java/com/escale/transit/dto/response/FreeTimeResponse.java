package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.transit.enums.FreeTimeStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Calcul d'une période de franchise à la date du jour (fuseau métier). */
public record FreeTimeResponse(
        FreeTimeStatus status,
        @Schema(description = "Dernier jour gratuit (le jour de départ compte comme premier jour)") LocalDate lastFreeDay,
        @Schema(description = "Jours gratuits restants, 0 le dernier jour ; absent si la période est terminée ou dépassée")
        Integer daysRemaining,
        @Schema(description = "Jours facturés au-delà de la franchise") Integer daysExceeded,
        @Schema(description = "Jours dépassés × tarif journalier ; absent sans tarif") BigDecimal penaltyAmount) {

    public static final FreeTimeResponse NOT_TRACKED =
            new FreeTimeResponse(FreeTimeStatus.NOT_TRACKED, null, null, null, null);
}
