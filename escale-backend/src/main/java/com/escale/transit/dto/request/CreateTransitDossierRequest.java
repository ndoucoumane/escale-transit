package com.escale.transit.dto.request;

import java.time.LocalDate;
import java.util.UUID;

import com.escale.common.validation.ValidationPatterns;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Le numéro de dossier et le statut initial (DRAFT) sont fixés par le serveur. */
public record CreateTransitDossierRequest(
        @Schema(description = "Client actif") @NotNull UUID clientId,
        @NotNull DossierType dossierType,
        @NotNull TransportMode transportMode,
        @Schema(description = "Nature de l'opération (texte libre, ex. mise à la consommation)")
        @Size(max = 100) String operationType,
        @NotBlank @Size(max = 200) String subject,
        @Size(max = 2000) String goodsDescription,
        @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String originCountry,
        @Pattern(regexp = ValidationPatterns.COUNTRY_CODE, message = "doit être un code pays ISO à 2 lettres") String destinationCountry,
        @Size(max = 100) String portOfLoading,
        @Size(max = 100) String portOfDischarge,
        @Size(max = 100) String vesselName,
        LocalDate departureDate,
        LocalDate arrivalDate,
        LocalDate estimatedDeliveryDate,
        @Schema(description = "NORMAL par défaut") DossierPriority priority,
        @Schema(description = "Agent responsable principal : utilisateur actif disposant de TRANSIT_DOSSIER_UPDATE")
        UUID assignedUserId,
        @Size(max = 4000) String notes) {
}
