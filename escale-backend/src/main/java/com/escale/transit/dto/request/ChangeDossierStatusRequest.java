package com.escale.transit.dto.request;

import com.escale.transit.enums.DossierStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangeDossierStatusRequest(
        @NotNull DossierStatus status,
        @Schema(description = "Obligatoire pour bloquer, annuler ou rouvrir un dossier")
        @Size(max = 500) String reason,
        @Schema(description = "Version lue ; 409 si le dossier a été modifié entre-temps") @NotNull Long version) {
}
