package com.escale.transit.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.FreightTerms;
import io.swagger.v3.oas.annotations.media.Schema;

public record BillOfLadingResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        String blNumber,
        BillOfLadingType blType,
        @Schema(description = "Précision du type lorsque blType = OTHER ; null sinon") String blTypeOther,
        String shippingCompany,
        String vesselName,
        String portOfLoading,
        String portOfDischarge,
        LocalDate shipmentDate,
        LocalDate arrivalDate,
        FreightTerms freightTerms,
        @Schema(description = "Lieu de paiement lorsque freightTerms = PAYABLE_ELSEWHERE ; null sinon") String freightPayableAt,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
