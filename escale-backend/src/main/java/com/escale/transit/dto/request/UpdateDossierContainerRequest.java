package com.escale.transit.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Chargement et franchise d'un conteneur pour ce dossier (le conteneur lui-même ne change pas). */
public record UpdateDossierContainerRequest(
        @Size(max = 50) String sealNumber,
        @Size(max = 1000) String goodsDescription,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal grossWeightKg,
        @Positive Integer packageCount,
        @Schema(description = "Débarquement au port : premier jour de franchise (surestaries)") LocalDate dischargeDate,
        @Min(0) @Max(365) Integer demurrageFreeDays,
        @Schema(description = "Surestaries par jour au-delà de la franchise, en FCFA")
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal demurrageDailyRate,
        @Schema(description = "Sortie du port : fin des surestaries, premier jour de franchise (détention)") LocalDate portExitDate,
        @Min(0) @Max(365) Integer detentionFreeDays,
        @Schema(description = "Détention par jour au-delà de la franchise, en FCFA")
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal detentionDailyRate,
        @Schema(description = "Retour du conteneur vide au dépôt : fin de la détention") LocalDate emptyReturnDate,
        @NotNull Long version) {
}
