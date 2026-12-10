package com.escale.transit.dto.request;

import java.time.LocalDate;

import com.escale.transit.enums.CustomsCircuit;
import com.escale.transit.enums.CustomsStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateCustomsDeclarationRequest(
        @NotBlank @Size(max = 50) String declarationNumber,
        LocalDate declarationDate,
        @NotBlank @Size(max = 100) String customsOffice,
        @Size(max = 50) String customsRegime,
        @NotNull CustomsStatus customsStatus,
        @Schema(description = "Circuit attribué par la douane ; interdit sur un brouillon (DRAFT)") CustomsCircuit customsCircuit,
        @Size(max = 100) String customsReference,
        @Size(max = 2000) String notes,
        @Schema(description = "Version lue ; 409 si modifiée entre-temps") @NotNull Long version) {
}
