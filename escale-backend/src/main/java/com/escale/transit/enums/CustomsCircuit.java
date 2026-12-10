package com.escale.transit.enums;

/** Circuit de dédouanement attribué par la douane (sélectivité des contrôles) après le dépôt de la déclaration. */
public enum CustomsCircuit {
    /** Bon à enlever sans contrôle. */
    GREEN,
    /** Contrôle documentaire. */
    YELLOW,
    /** Visite physique de la marchandise. */
    RED
}
