package com.escale.transit.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.CustomsCircuit;
import com.escale.transit.enums.CustomsStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record CustomsDeclarationResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        String declarationNumber,
        LocalDate declarationDate,
        String customsOffice,
        String customsRegime,
        CustomsStatus customsStatus,
        @Schema(description = "Circuit de dédouanement ; null tant que non attribué") CustomsCircuit customsCircuit,
        String customsReference,
        String notes,
        @Schema(description = "Vrai tant que la déclaration n'a pas été déposée (DRAFT)") boolean deletable,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
