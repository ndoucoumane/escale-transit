package com.escale.transit.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.transit.enums.BescStatus;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Création ou remplacement d'un frais ; {@code version} est obligatoire en modification uniquement. */
public record DossierFeeRequest(
        @NotNull FeeType feeType,
        @Schema(description = "Précision du type : obligatoire si feeType = OTHER, ignorée sinon", example = "Frais de magasinage")
        @Size(max = 100) String feeTypeOther,
        @Schema(description = "Obligatoire, sauf pour une facture BAD / BSC d'import : il vaut alors BAD + BSC")
        @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @Schema(description = "Facture BAD / BSC d'un dossier d'import : montant BAD, obligatoire ; ignoré sinon")
        @Positive @Digits(integer = 13, fraction = 2) BigDecimal badAmount,
        @Schema(description = "Facture BAD / BSC d'un dossier d'import : montant BSC, facultatif ; ignoré sinon")
        @Positive @Digits(integer = 13, fraction = 2) BigDecimal bscAmount,
        @Schema(description = "Facture BAD / BSC d'un dossier d'import : IN_PROGRESS par défaut ; ignoré sinon")
        BescStatus bescStatus,
        @Schema(description = "Code ISO 4217, XOF par défaut", example = "XOF")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "doit être un code devise ISO à 3 lettres") String currency,
        @Schema(description = "Numéro de facture ou de quittance") @Size(max = 100) String reference,
        @Schema(description = "Bénéficiaire du paiement") @Size(max = 150) String payee,
        @Schema(description = "Date de la facture ; ne peut pas être dans le futur") LocalDate feeDate,
        @Schema(description = "TO_PAY par défaut") FeePaymentStatus paymentStatus,
        @Schema(description = "Obligatoire si PAID, ignorée sinon ; ni future ni antérieure à la facture") LocalDate paidDate,
        @Size(max = 2000) String notes,
        @Schema(description = "Version lue (modification uniquement)") Long version) {
}
