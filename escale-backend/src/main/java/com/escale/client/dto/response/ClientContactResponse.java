package com.escale.client.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ClientContactResponse(
        UUID id,
        UUID clientId,
        String firstName,
        String lastName,
        String jobTitle,
        String email,
        String phone,
        boolean primary,
        Instant createdAt,
        Instant updatedAt) {
}
