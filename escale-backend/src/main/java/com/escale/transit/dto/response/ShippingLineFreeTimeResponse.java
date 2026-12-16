package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ShippingLineFreeTimeResponse(
        UUID id,
        String shippingLine,
        Integer demurrageFreeDays,
        BigDecimal demurrageDailyRate,
        Integer detentionFreeDays,
        BigDecimal detentionDailyRate,
        String notes,
        Instant updatedAt,
        Long version) {
}
