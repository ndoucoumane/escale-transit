package com.escale.transit.entity;

import java.time.Instant;

import com.escale.common.persistence.BaseEntity;
import com.escale.transit.enums.AssignmentRole;
import com.escale.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Affectation d'un agent à un dossier. Retirer une affectation la clôture ({@link #end}) :
 * elle n'est jamais supprimée, l'historique des affectations est donc complet.
 */
@Getter
@Entity
@Table(name = "dossier_assignment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DossierAssignment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_in_dossier", nullable = false, updatable = false, length = 20)
    private AssignmentRole roleInDossier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by", updatable = false)
    private User assignedBy;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unassigned_by")
    private User unassignedBy;

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    public static DossierAssignment start(TransitDossier dossier, User user, AssignmentRole role, User assignedBy,
                                          Instant now) {
        DossierAssignment assignment = new DossierAssignment();
        assignment.dossier = dossier;
        assignment.user = user;
        assignment.roleInDossier = role;
        assignment.assignedBy = assignedBy;
        assignment.assignedAt = now;
        return assignment;
    }

    public boolean isActive() {
        return unassignedAt == null;
    }

    public void end(User endedBy, Instant now) {
        if (isActive()) {
            this.unassignedBy = endedBy;
            this.unassignedAt = now;
        }
    }
}
