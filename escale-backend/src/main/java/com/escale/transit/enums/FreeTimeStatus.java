package com.escale.transit.enums;

/** Situation d'un conteneur au regard d'une période de franchise. */
public enum FreeTimeStatus {
    /** Date de départ ou nombre de jours de franchise non renseigné. */
    NOT_TRACKED,
    /** Franchise en cours, échéance encore lointaine. */
    RUNNING,
    /** Franchise en cours, échéance dans le délai d'alerte. */
    EXPIRING,
    /** Franchise dépassée, pénalités en cours. */
    EXCEEDED,
    /** Période terminée dans la franchise : rien à payer. */
    ENDED_IN_TIME,
    /** Période terminée hors franchise : pénalités dues. */
    ENDED_LATE;

    /** Situation qui demande l'attention de l'équipe. */
    public boolean isAlert() {
        return this == EXPIRING || this == EXCEEDED;
    }
}
