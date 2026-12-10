package com.escale.transit.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.escale.transit.enums.AttachmentOwnerType;
import io.swagger.v3.oas.annotations.media.Schema;

public record AttachmentResponse(
        UUID id,
        AttachmentOwnerType ownerType,
        UUID ownerId,
        String fileName,
        @Schema(description = "application/pdf, image/png ou image/jpeg") String contentType,
        long sizeBytes,
        @Schema(description = "Empreinte SHA-256 du contenu (hexadécimal)") String sha256,
        Instant createdAt) {
}
