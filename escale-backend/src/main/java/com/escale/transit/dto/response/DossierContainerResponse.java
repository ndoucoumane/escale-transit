package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DossierContainerResponse(
        UUID id,
        UUID dossierId,
        ContainerResponse container,
        String sealNumber,
        String goodsDescription,
        BigDecimal grossWeightKg,
        Integer packageCount,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
