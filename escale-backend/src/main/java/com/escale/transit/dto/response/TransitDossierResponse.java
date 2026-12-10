package com.escale.transit.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import com.escale.client.dto.response.ClientSummaryResponse;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import com.escale.user.dto.response.UserSummaryResponse;
import io.swagger.v3.oas.annotations.media.Schema;

public record TransitDossierResponse(
        UUID id,
        String dossierNumber,
        ClientSummaryResponse client,
        DossierType dossierType,
        TransportMode transportMode,
        String operationType,
        String subject,
        String goodsDescription,
        String originCountry,
        String destinationCountry,
        String portOfLoading,
        String portOfDischarge,
        String vesselName,
        LocalDate departureDate,
        LocalDate arrivalDate,
        LocalDate estimatedDeliveryDate,
        LocalDate actualDeliveryDate,
        DossierStatus status,
        @Schema(description = "Statuts atteignables depuis le statut actuel (selon le cycle de vie, hors permissions)")
        Set<DossierStatus> allowedTransitions,
        DossierPriority priority,
        UserSummaryResponse assignedUser,
        @Schema(description = "Faux si le dossier est clôturé, annulé ou archivé")
        boolean editable,
        boolean archived,
        Instant closedAt,
        Instant archivedAt,
        String notes,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt,
        @Schema(description = "À renvoyer lors des modifications (verrouillage optimiste)")
        Long version) {
}
