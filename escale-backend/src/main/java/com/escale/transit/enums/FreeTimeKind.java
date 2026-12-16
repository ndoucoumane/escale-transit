package com.escale.transit.enums;

/** Période de franchise d'un conteneur, chacune facturée par la compagnie maritime une fois dépassée. */
public enum FreeTimeKind {
    /** Surestaries : du débarquement à la sortie du port (conteneur plein). */
    DEMURRAGE,
    /** Détention : de la sortie du port au retour à vide au dépôt. */
    DETENTION
}
