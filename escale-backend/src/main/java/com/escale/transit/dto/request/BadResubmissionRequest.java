package com.escale.transit.dto.request;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Resoumission d'une facture BAD / BSC complétée après un renvoi. */
public record BadResubmissionRequest(
        @Schema(description = "Ni future ni antérieure au renvoi") @NotNull LocalDate resubmittedOn) {
}
