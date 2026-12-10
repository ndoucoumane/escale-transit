package com.escale.transit.enums;

/**
 * Cycle de vie d'un dossier. Les transitions autorisées sont définies dans
 * {@code DossierStatusPolicy}, jamais dans les contrôleurs.
 */
public enum DossierStatus {
    DRAFT,
    OPEN,
    IN_PROGRESS,
    BLOCKED,
    COMPLETED,
    CLOSED,
    CANCELLED;

    /** Statut final : le dossier ne peut plus évoluer ni être modifié. */
    public boolean isTerminal() {
        return this == CLOSED || this == CANCELLED;
    }

    /** Dossier en cours de traitement (exclut les brouillons et les dossiers terminés). */
    public boolean isActive() {
        return this == OPEN || this == IN_PROGRESS || this == BLOCKED || this == COMPLETED;
    }
}
