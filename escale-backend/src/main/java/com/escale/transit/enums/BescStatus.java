package com.escale.transit.enums;

/**
 * Traitement de la facture BAD / BSC (BESC) par la douane ou le COSEC : en cours, renvoyée pour être
 * complétée, puis validée.
 */
public enum BescStatus {
    IN_PROGRESS,
    /** Renvoyée : des informations manquent ; repasse « en cours » une fois complétée et resoumise. */
    RETURNED,
    VALIDATED
}
