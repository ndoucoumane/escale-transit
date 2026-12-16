package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.AirWaybillType;

public record AirWaybillResponse(
        UUID id,
        UUID dossierId,
        String dossierNumber,
        String awbNumber,
        AirWaybillType awbType,
        String airline,
        String flightNumber,
        String airportOfDeparture,
        String airportOfDestination,
        LocalDate flightDate,
        LocalDate arrivalDate,
        Integer packageCount,
        BigDecimal grossWeightKg,
        BigDecimal chargeableWeightKg,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
