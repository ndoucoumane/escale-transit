package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DossierContainerResponse(
        UUID id,
        UUID dossierId,
        ContainerResponse container,
        String sealNumber,
        String goodsDescription,
        BigDecimal grossWeightKg,
        Integer packageCount,
        LocalDate dischargeDate,
        Integer demurrageFreeDays,
        BigDecimal demurrageDailyRate,
        LocalDate portExitDate,
        Integer detentionFreeDays,
        BigDecimal detentionDailyRate,
        LocalDate emptyReturnDate,
        FreeTimeResponse demurrage,
        FreeTimeResponse detention,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
