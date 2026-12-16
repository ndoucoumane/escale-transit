package com.escale.transit.enums;

/** Nature d'un frais engagé pour un dossier. */
public enum FeeType {
    /** Facture de la compagnie maritime pour le bon à délivrer (BAD). */
    BAD_INVOICE,
    /** Frais d'émission de la lettre de transport aérien (LTA), facturés par la compagnie ou l'agent de fret. */
    AIR_WAYBILL,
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
    /** Surestaries : conteneur plein resté au port après la franchise (compagnie maritime). */
    DEMURRAGE,
    /** Détention : conteneur vide non rendu après la franchise (compagnie maritime). */
    DETENTION,
    /** Magasinage : stockage du conteneur sur le terminal (port). */
    STORAGE,
    OTHER
}
