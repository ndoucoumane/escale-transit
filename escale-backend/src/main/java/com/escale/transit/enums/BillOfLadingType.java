package com.escale.transit.enums;

/** Types de connaissement utilisés par Escale. */
public enum BillOfLadingType {
    /** BL original, négociable : sa remise conditionne la livraison. */
    ORIGINAL,
    /** Sea Waybill : non négociable, la marchandise est livrée au destinataire désigné sans original. */
    SEAWAY_BILL,
    /** Copie du BL, non originale. */
    COPY
}
