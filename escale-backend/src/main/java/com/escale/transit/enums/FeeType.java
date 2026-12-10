package com.escale.transit.enums;

/** Nature d'un frais engagé pour un dossier. */
public enum FeeType {
    /** Facture de la compagnie maritime pour le bon à délivrer (BAD). */
    BAD_INVOICE,
    /** Taxe portuaire. */
    PORT_TAX,
    /** Manutention au terminal. */
    HANDLING,
    /** Bordereau de suivi de cargaison. */
    BSC,
    /** Escorte douanière. */
    ESCORT,
    /** Frais de brigade. */
    BRIGADE,
    OTHER
}
