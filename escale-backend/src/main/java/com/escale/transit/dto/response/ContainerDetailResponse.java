package com.escale.transit.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.escale.transit.enums.DossierStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record ContainerDetailResponse(
        ContainerResponse container,
        @Schema(description = "Rattachements les plus récents d'abord (50 au plus)") List<Usage> usages) {

    public record Usage(UUID associationId, UUID dossierId, String dossierNumber, DossierStatus dossierStatus,
                        String sealNumber, Instant attachedAt) {
    }
}
