package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.escale.transit.enums.ContainerType;

public record ContainerResponse(
        UUID id,
        String containerNumber,
        ContainerType containerType,
        int sizeFeet,
        BigDecimal tareWeightKg,
        BigDecimal maxWeightKg,
        Instant createdAt) {
}
