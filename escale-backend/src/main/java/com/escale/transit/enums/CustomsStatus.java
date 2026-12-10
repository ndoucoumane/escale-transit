package com.escale.transit.enums;

/** Avancement d'une déclaration auprès de la douane. */
public enum CustomsStatus {
    /** En préparation, non déposée : seule étape où la déclaration peut être supprimée. */
    DRAFT,
    /** Déposée auprès du bureau de douane. */
    LODGED,
    /** En cours de contrôle (visite, vérification documentaire). */
    UNDER_INSPECTION,
    /** Mainlevée / bon à enlever obtenu. */
    RELEASED,
    REJECTED,
    CANCELLED
}
