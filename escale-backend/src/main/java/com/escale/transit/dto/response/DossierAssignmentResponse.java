package com.escale.transit.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.escale.transit.enums.AssignmentRole;
import com.escale.user.dto.response.UserSummaryResponse;

public record DossierAssignmentResponse(
        UUID id,
        UUID dossierId,
        UserSummaryResponse user,
        AssignmentRole roleInDossier,
        UserSummaryResponse assignedBy,
        Instant assignedAt,
        UserSummaryResponse unassignedBy,
        Instant unassignedAt,
        boolean active) {
}
