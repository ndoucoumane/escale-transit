package com.escale.transit;

import static com.escale.transit.enums.DossierStatus.BLOCKED;
import static com.escale.transit.enums.DossierStatus.CANCELLED;
import static com.escale.transit.enums.DossierStatus.CLOSED;
import static com.escale.transit.enums.DossierStatus.COMPLETED;
import static com.escale.transit.enums.DossierStatus.DRAFT;
import static com.escale.transit.enums.DossierStatus.IN_PROGRESS;
import static com.escale.transit.enums.DossierStatus.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;

import com.escale.transit.enums.DossierStatus;
import com.escale.transit.service.DossierStatusPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DossierStatusPolicyTest {

    /** Matrice complète attendue : toute transition absente d'ici doit être refusée. */
    private static final Set<String> EXPECTED = Set.of(
            "DRAFT>OPEN", "DRAFT>CANCELLED",
            "OPEN>IN_PROGRESS", "OPEN>CANCELLED",
            "IN_PROGRESS>BLOCKED", "IN_PROGRESS>COMPLETED", "IN_PROGRESS>CANCELLED",
            "BLOCKED>IN_PROGRESS", "BLOCKED>CANCELLED",
            "COMPLETED>CLOSED", "COMPLETED>IN_PROGRESS");

    @ParameterizedTest
    @EnumSource(DossierStatus.class)
    void allowsExactlyTheDocumentedTransitions(DossierStatus from) {
        for (DossierStatus to : DossierStatus.values()) {
            assertThat(DossierStatusPolicy.isAllowed(from, to))
                    .as("%s → %s", from, to)
                    .isEqualTo(EXPECTED.contains(from + ">" + to));
        }
    }

    @Test
    void terminalStatusesHaveNoExit() {
        assertThat(DossierStatusPolicy.allowedFrom(CLOSED)).isEmpty();
        assertThat(DossierStatusPolicy.allowedFrom(CANCELLED)).isEmpty();
        assertThat(EnumSet.of(CLOSED, CANCELLED)).allMatch(DossierStatus::isTerminal);
        assertThat(CANCELLED.isActive()).as("un dossier annulé n'est pas actif").isFalse();
        assertThat(DRAFT.isActive()).isFalse();
    }

    @Test
    void sensitiveTransitionsRequireReasonAndClosePermission() {
        assertThat(DossierStatusPolicy.requiresReason(IN_PROGRESS, BLOCKED)).isTrue();
        assertThat(DossierStatusPolicy.requiresReason(OPEN, CANCELLED)).isTrue();
        assertThat(DossierStatusPolicy.requiresReason(COMPLETED, IN_PROGRESS)).isTrue();
        assertThat(DossierStatusPolicy.requiresReason(BLOCKED, IN_PROGRESS)).isFalse();
        assertThat(DossierStatusPolicy.requiresReason(DRAFT, OPEN)).isFalse();

        assertThat(DossierStatusPolicy.requiresClosePermission(COMPLETED, CLOSED)).isTrue();
        assertThat(DossierStatusPolicy.requiresClosePermission(DRAFT, CANCELLED)).isTrue();
        assertThat(DossierStatusPolicy.requiresClosePermission(COMPLETED, IN_PROGRESS)).isTrue();
        assertThat(DossierStatusPolicy.requiresClosePermission(IN_PROGRESS, COMPLETED)).isFalse();
        assertThat(DossierStatusPolicy.requiresClosePermission(BLOCKED, IN_PROGRESS)).isFalse();
    }
}
