package com.escale.transit.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.transit.enums.ContainerType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Rattache un conteneur au dossier. S'il est inconnu, il est enregistré : type et taille sont alors
 * obligatoires. S'il existe, les caractéristiques fournies doivent concorder (409 CONTAINER_MISMATCH).
 */
public record AttachContainerRequest(
        @Schema(description = "Numéro ISO 6346, ex. CSQU3054383") @NotBlank @Size(max = 20) String containerNumber,
        ContainerType containerType,
        @Schema(description = "10, 20, 40 ou 45") Integer sizeFeet,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal tareWeightKg,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal maxWeightKg,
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
        @Schema(description = "Retour du conteneur vide au dépôt : fin de la détention") LocalDate emptyReturnDate) {
}
