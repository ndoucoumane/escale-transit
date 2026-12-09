package com.escale.client.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.escale.client.enums.ClientStatus;
import com.escale.client.enums.ClientType;
import io.swagger.v3.oas.annotations.media.Schema;

public record ClientResponse(
        UUID id,
        String code,
        String companyName,
        ClientType clientType,
        String ninea,
        String nif,
        String email,
        String phone,
        String address,
        String city,
        String countryCode,
        ClientStatus status,
        String notes,
        @Schema(description = "À renvoyer lors de la modification (verrouillage optimiste)")
        Long version,
        Instant createdAt,
        Instant updatedAt) {
}
