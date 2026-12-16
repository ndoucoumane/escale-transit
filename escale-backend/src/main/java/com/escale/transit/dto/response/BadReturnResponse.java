package com.escale.transit.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.escale.transit.enums.BadReturnIssuer;
import io.swagger.v3.oas.annotations.media.Schema;

public record BadReturnResponse(
        UUID id,
        LocalDate returnedOn,
        BadReturnIssuer returnedBy,
        String reason,
        @Schema(description = "Null tant que le renvoi attend d'être complété") LocalDate resubmittedOn,
        Instant createdAt) {
}
