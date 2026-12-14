package com.escale.transit.enums;

/** Conditions de paiement du fret mentionnées sur le connaissement. */
public enum FreightTerms {
    /** Fret payé au départ par l'expéditeur. */
    PREPAID,
    /** Fret payable à destination par le destinataire. */
    COLLECT,
    /** Fret payable dans un autre lieu, précisé sur le BL. */
    PAYABLE_ELSEWHERE
}
