package com.escale.transit.dto.request;

import java.util.UUID;

import com.escale.transit.enums.AssignmentRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record AssignUserRequest(
        @Schema(description = "Utilisateur actif disposant de TRANSIT_DOSSIER_UPDATE") @NotNull UUID userId,
        @Schema(description = "LEAD remplace le responsable principal actuel") @NotNull AssignmentRole role) {
}
