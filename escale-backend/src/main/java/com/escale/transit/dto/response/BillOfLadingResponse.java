package com.escale.transit.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.BillOfLadingType;

public record BillOfLadingResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        String blNumber,
        BillOfLadingType blType,
        String shippingCompany,
        String vesselName,
        String portOfLoading,
        String portOfDischarge,
        LocalDate shipmentDate,
        LocalDate arrivalDate,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
