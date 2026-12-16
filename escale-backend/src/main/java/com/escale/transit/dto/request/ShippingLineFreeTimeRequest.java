package com.escale.transit.dto.request;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Franchise habituelle d'un armateur ; la version est obligatoire en modification. */
public record ShippingLineFreeTimeRequest(
        @Schema(description = "Nom de la compagnie, tel que saisi sur les dossiers", example = "MSC")
        @NotBlank @Size(max = 100) String shippingLine,
        @NotNull @Min(0) @Max(365) Integer demurrageFreeDays,
        @Schema(description = "FCFA par jour au-delà de la franchise")
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal demurrageDailyRate,
        @NotNull @Min(0) @Max(365) Integer detentionFreeDays,
        @Schema(description = "FCFA par jour au-delà de la franchise")
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal detentionDailyRate,
        @Size(max = 500) String notes,
        Long version) {
}
