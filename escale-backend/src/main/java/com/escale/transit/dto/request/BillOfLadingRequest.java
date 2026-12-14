package com.escale.transit.dto.request;

import java.time.LocalDate;

import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.FreightTerms;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Création ou remplacement d'un BL ; {@code version} est obligatoire en modification uniquement. */
public record BillOfLadingRequest(
        @Schema(description = "Normalisé en majuscules sans espace ; unique au sein du dossier")
        @NotBlank @Size(max = 50) String blNumber,
        @NotNull BillOfLadingType blType,
        @Schema(description = "Précision du type : obligatoire si blType = OTHER, ignorée sinon", example = "Sea Waybill")
        @Size(max = 100) String blTypeOther,
        @Size(max = 100) String shippingCompany,
        @Size(max = 100) String vesselName,
        @Size(max = 100) String portOfLoading,
        @Size(max = 100) String portOfDischarge,
        LocalDate shipmentDate,
        LocalDate arrivalDate,
        @Schema(description = "Conditions de fret (facultatives)") FreightTerms freightTerms,
        @Schema(description = "Lieu de paiement du fret : obligatoire si freightTerms = PAYABLE_ELSEWHERE, ignoré sinon")
        @Size(max = 100) String freightPayableAt,
        @Schema(description = "Version lue (modification uniquement)") Long version) {
}
