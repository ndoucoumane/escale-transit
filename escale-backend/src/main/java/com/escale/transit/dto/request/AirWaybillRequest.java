package com.escale.transit.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.transit.enums.AirWaybillType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Création ou remplacement d'une LTA ; {@code version} est obligatoire en modification uniquement. */
public record AirWaybillRequest(
        @Schema(description = "Normalisé en majuscules sans espace ; unique au sein du dossier", example = "057-12345675")
        @NotBlank @Size(max = 50) String awbNumber,
        @NotNull AirWaybillType awbType,
        @Size(max = 100) String airline,
        @Schema(description = "Normalisé en majuscules sans espace", example = "AF718") @Size(max = 20) String flightNumber,
        @Schema(example = "CDG - Paris-Charles de Gaulle") @Size(max = 100) String airportOfDeparture,
        @Schema(example = "DSS - Dakar Blaise Diagne") @Size(max = 100) String airportOfDestination,
        LocalDate flightDate,
        LocalDate arrivalDate,
        @Positive Integer packageCount,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal grossWeightKg,
        @Schema(description = "Poids taxable, jamais inférieur au poids brut")
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal chargeableWeightKg,
        @Schema(description = "Version lue (modification uniquement)") Long version) {
}
