package com.escale.transit.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.escale.client.dto.response.ClientSummaryResponse;
import com.escale.transit.enums.AssignmentRole;
import com.escale.transit.enums.CustomsStatus;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.user.dto.response.UserSummaryResponse;

/** Vue de synthèse d'un dossier, pour un tableau de bord ou un en-tête d'écran. */
public record TransitDossierSummaryResponse(
        UUID id,
        String dossierNumber,
        DossierStatus status,
        DossierPriority priority,
        ClientSummaryResponse client,
        List<Assignee> activeAssignees,
        Declarations declarations,
        long billOfLadingCount,
        Containers containers,
        List<FeeTotal> fees,
        LastStatusChange lastStatusChange,
        Instant createdAt,
        Instant closedAt,
        boolean archived) {

    public record Assignee(UserSummaryResponse user, AssignmentRole role, Instant since) {
    }

    public record Declarations(long total, Map<CustomsStatus, Long> byStatus) {
    }

    public record Containers(long count, BigDecimal totalGrossWeightKg, long totalPackages) {
    }

    /** Frais par devise (les montants de devises différentes ne s'additionnent pas). */
    public record FeeTotal(String currency, long count, BigDecimal total, BigDecimal paid, BigDecimal toPay) {
    }

    public record LastStatusChange(DossierStatus status, Instant changedAt, UserSummaryResponse changedBy) {
    }
}
