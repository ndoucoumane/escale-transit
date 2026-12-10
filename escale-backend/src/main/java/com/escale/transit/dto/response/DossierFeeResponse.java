package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import io.swagger.v3.oas.annotations.media.Schema;

public record DossierFeeResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        FeeType feeType,
        @Schema(description = "Précision du type lorsque feeType = OTHER ; null sinon") String feeTypeOther,
        BigDecimal amount,
        String currency,
        String reference,
        String payee,
        LocalDate feeDate,
        FeePaymentStatus paymentStatus,
        LocalDate paidDate,
        String notes,
        @Schema(description = "Vrai tant que le frais n'est pas réglé") boolean deletable,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
