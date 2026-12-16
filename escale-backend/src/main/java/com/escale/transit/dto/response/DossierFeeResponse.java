package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.escale.transit.enums.BescStatus;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import io.swagger.v3.oas.annotations.media.Schema;

public record DossierFeeResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        FeeType feeType,
        @Schema(description = "Précision du type lorsque feeType = OTHER ; null sinon") String feeTypeOther,
        @Schema(description = "Total ; pour une facture BAD / BSC, somme des deux montants") BigDecimal amount,
        @Schema(description = "Facture BAD / BSC d'import : montant BAD ; null sinon") BigDecimal badAmount,
        @Schema(description = "Facture BAD / BSC d'import : montant BSC ; null sinon") BigDecimal bscAmount,
        @Schema(description = "Facture BAD / BSC d'import : traitement du BESC ; null sinon") BescStatus bescStatus,
        String currency,
        String reference,
        String payee,
        LocalDate feeDate,
        FeePaymentStatus paymentStatus,
        LocalDate paidDate,
        String notes,
        @Schema(description = "Renvois de la facture BAD / BSC, du plus ancien au plus récent ; vide sinon")
        List<BadReturnResponse> returns,
        @Schema(description = "Vrai tant que le frais n'est pas réglé") boolean deletable,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
