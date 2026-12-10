package com.escale.transit.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Informations de chargement d'un conteneur pour ce dossier (le conteneur lui-même ne change pas). */
public record UpdateDossierContainerRequest(
        @Size(max = 50) String sealNumber,
        @Size(max = 1000) String goodsDescription,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal grossWeightKg,
        @Positive Integer packageCount,
        @NotNull Long version) {
}
