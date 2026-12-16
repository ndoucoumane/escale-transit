package com.escale.transit.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.BescStatus;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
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

/** Frais engagé pour un dossier (facture BAD, taxe de port, manutention...), à payer ou réglé. */
@Getter
@Entity
@Table(name = "dossier_fee")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DossierFee extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @Enumerated(EnumType.STRING)
    @Column(name = "fee_type", nullable = false, length = 20)
    private FeeType feeType;

    /** Précision du type lorsque {@code feeType} vaut OTHER ; toujours nulle sinon. */
    @Column(name = "fee_type_other", length = 100)
    private String feeTypeOther;

    /** Total du frais ; pour une facture BAD / BSC, somme des deux montants. */
    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    /** Part BAD d'une facture BAD / BSC (dossier d'import) ; nulle pour tout autre frais. */
    @Column(name = "bad_amount", precision = 15, scale = 2)
    private BigDecimal badAmount;

    /** Part BSC d'une facture BAD / BSC, facultative ; nulle pour tout autre frais. */
    @Column(name = "bsc_amount", precision = 15, scale = 2)
    private BigDecimal bscAmount;

    /** Traitement du BESC d'une facture BAD / BSC ; nul pour tout autre frais. */
    @Enumerated(EnumType.STRING)
    @Column(name = "besc_status", length = 15)
    private BescStatus bescStatus;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    /** Numéro de facture ou de quittance. */
    @Column(name = "reference", length = 100)
    private String reference;

    /** Bénéficiaire du paiement (compagnie, port, terminal...). */
    @Column(name = "payee", length = 150)
    private String payee;

    @Column(name = "fee_date")
    private LocalDate feeDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 10)
    private FeePaymentStatus paymentStatus;

    @Column(name = "paid_date")
    private LocalDate paidDate;

    @Column(name = "notes", length = 2000)
    private String notes;

    public static DossierFee create(TransitDossier dossier, FeeDetails details) {
        DossierFee fee = new DossierFee();
        fee.dossier = dossier;
        fee.apply(details);
        return fee;
    }

    public void update(FeeDetails details) {
        apply(details);
    }

    /** Renvoi de la facture BAD / BSC : elle attend d'être complétée. */
    public void markReturned() {
        this.bescStatus = BescStatus.RETURNED;
    }

    /** Facture complétée et resoumise : son traitement reprend. */
    public void markResubmitted() {
        this.bescStatus = BescStatus.IN_PROGRESS;
    }

    /** Un frais réglé reste une trace comptable : il faut d'abord le repasser « à payer » pour le supprimer. */
    public boolean isDeletable() {
        return paymentStatus == FeePaymentStatus.TO_PAY;
    }

    private void apply(FeeDetails details) {
        this.feeType = details.feeType();
        this.feeTypeOther = details.feeTypeOther();
        this.amount = details.amount();
        this.badAmount = details.badAmount();
        this.bscAmount = details.bscAmount();
        this.bescStatus = details.bescStatus();
        this.currency = details.currency();
        this.reference = details.reference();
        this.payee = details.payee();
        this.feeDate = details.feeDate();
        this.paymentStatus = details.paymentStatus();
        this.paidDate = details.paidDate();
        this.notes = details.notes();
    }

    public record FeeDetails(FeeType feeType, String feeTypeOther, BigDecimal amount, BigDecimal badAmount,
                             BigDecimal bscAmount, BescStatus bescStatus, String currency, String reference,
                             String payee, LocalDate feeDate, FeePaymentStatus paymentStatus, LocalDate paidDate,
                             String notes) {
    }
}
