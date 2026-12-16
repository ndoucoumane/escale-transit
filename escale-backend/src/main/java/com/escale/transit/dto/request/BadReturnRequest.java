package com.escale.transit.dto.request;

import java.time.LocalDate;

import com.escale.transit.enums.BadReturnIssuer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Renvoi d'une facture BAD / BSC : qui la renvoie, quand, et ce qu'il manque. */
public record BadReturnRequest(
        @Schema(description = "Ne peut pas être dans le futur") @NotNull LocalDate returnedOn,
        @NotNull BadReturnIssuer returnedBy,
        @Schema(description = "Informations manquantes à compléter", example = "Facture commerciale non signée")
        @NotBlank @Size(max = 1000) String reason) {
}
