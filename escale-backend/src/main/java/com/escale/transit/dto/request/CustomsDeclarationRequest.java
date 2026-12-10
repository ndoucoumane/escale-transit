package com.escale.transit.dto.request;

import java.time.LocalDate;

import com.escale.transit.enums.CustomsCircuit;
import com.escale.transit.enums.CustomsStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Création d'une déclaration en douane. */
public record CustomsDeclarationRequest(
        @Schema(description = "Normalisé en majuscules sans espace ; unique par bureau de douane")
        @NotBlank @Size(max = 50) String declarationNumber,
        @Schema(description = "Ne peut pas être dans le futur") LocalDate declarationDate,
        @NotBlank @Size(max = 100) String customsOffice,
        @Schema(description = "Code du régime douanier (texte libre)") @Size(max = 50) String customsRegime,
        @Schema(description = "DRAFT par défaut") CustomsStatus customsStatus,
        @Schema(description = "Circuit attribué par la douane ; interdit sur un brouillon (DRAFT)") CustomsCircuit customsCircuit,
        @Size(max = 100) String customsReference,
        @Size(max = 2000) String notes) {
}
