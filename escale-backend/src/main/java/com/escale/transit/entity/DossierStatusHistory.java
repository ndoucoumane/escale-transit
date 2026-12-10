package com.escale.transit.entity;

import java.time.Instant;

import com.escale.common.persistence.BaseEntity;
import com.escale.transit.enums.DossierStatus;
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
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Entrée d'historique des statuts : écrite une fois, jamais modifiée ni supprimée
 * (toutes les colonnes sont non modifiables et l'entité n'expose aucun mutateur).
 */
@Getter
@Entity
@Table(name = "dossier_status_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DossierStatusHistory extends BaseEntity {

    /** Attribué par PostgreSQL ; ordre chronologique fiable même pour des changements simultanés. */
    @Generated(event = EventType.INSERT)
    @Column(name = "entry_order", insertable = false, updatable = false)
    private Long entryOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    /** Null pour l'entrée de création du dossier. */
    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", length = 20, updatable = false)
    private DossierStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20, updatable = false)
    private DossierStatus newStatus;

    @Column(name = "reason", length = 500, updatable = false)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by", updatable = false)
    private User changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    public static DossierStatusHistory record(TransitDossier dossier, DossierStatus oldStatus, DossierStatus newStatus,
                                              String reason, User changedBy, Instant changedAt) {
        DossierStatusHistory entry = new DossierStatusHistory();
        entry.dossier = dossier;
        entry.oldStatus = oldStatus;
        entry.newStatus = newStatus;
        entry.reason = reason;
        entry.changedBy = changedBy;
        entry.changedAt = changedAt;
        return entry;
    }
}
