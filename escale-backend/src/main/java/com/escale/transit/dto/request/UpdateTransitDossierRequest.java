package com.escale.transit.dto.request;

import java.time.LocalDate;
import java.util.UUID;

import com.escale.common.validation.ValidationPatterns;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Remplacement des données d'un dossier. Le statut n'est pas modifiable ici
 * ({@code PATCH /status}) ; le numéro ne l'est jamais.
 */
public record UpdateTransitDossierRequest(
        @NotNull UUID clientId,
        @NotNull DossierType dossierType,
        @NotNull TransportMode transportMode,
        @Size(max = 100) String operationType,
        @NotBlank @Size(max = 200) String subject,
        @Size(max = 2000) String goodsDescription,
        @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String originCountry,
        @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String destinationCountry,
        @Size(max = 100) String portOfLoading,
        @Size(max = 100) String portOfDischarge,
        @Schema(description = "Compagnie maritime (armateur), texte libre")
        @Size(max = 100) String shippingLine,
        @Size(max = 100) String vesselName,
        LocalDate departureDate,
        LocalDate arrivalDate,
        LocalDate estimatedDeliveryDate,
        LocalDate actualDeliveryDate,
        UUID assignedUserId,
        @Size(max = 4000) String notes,
        @Schema(description = "Version lue ; 409 si le dossier a été modifié entre-temps") @NotNull Long version) {
}
