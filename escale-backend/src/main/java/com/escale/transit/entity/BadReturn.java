package com.escale.transit.entity;

import java.time.LocalDate;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.BadReturnIssuer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Renvoi d'une facture BAD / BSC pour informations manquantes ; clos à sa resoumission. */
@Getter
@Entity
@Table(name = "bad_return")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BadReturn extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fee_id", nullable = false, updatable = false)
    private DossierFee fee;

    @Column(name = "returned_on", nullable = false, updatable = false)
    private LocalDate returnedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "returned_by", nullable = false, updatable = false, length = 20)
    private BadReturnIssuer returnedBy;

    @Column(name = "reason", nullable = false, updatable = false, length = 1000)
    private String reason;

    /** Date à laquelle le dossier complété a été resoumis ; nulle tant que le renvoi est en attente. */
    @Column(name = "resubmitted_on")
    private LocalDate resubmittedOn;

    public static BadReturn create(DossierFee fee, LocalDate returnedOn, BadReturnIssuer returnedBy, String reason) {
        BadReturn badReturn = new BadReturn();
        badReturn.fee = fee;
        badReturn.returnedOn = returnedOn;
        badReturn.returnedBy = returnedBy;
        badReturn.reason = reason;
        return badReturn;
    }

    public boolean isOpen() {
        return resubmittedOn == null;
    }

    public void resubmit(LocalDate on) {
        this.resubmittedOn = on;
    }
}
