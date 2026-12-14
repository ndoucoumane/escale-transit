package com.escale.transit.entity;

import java.time.LocalDate;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.FreightTerms;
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

/** Connaissement (Bill of Lading) rattaché à un dossier. */
@Getter
@Entity
@Table(name = "bill_of_lading")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BillOfLading extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @Column(name = "bl_number", nullable = false, length = 50)
    private String blNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "bl_type", nullable = false, length = 10)
    private BillOfLadingType blType;

    /** Précision du type lorsque {@code blType} vaut OTHER ; toujours nulle sinon. */
    @Column(name = "bl_type_other", length = 100)
    private String blTypeOther;

    @Column(name = "shipping_company", length = 100)
    private String shippingCompany;

    @Column(name = "vessel_name", length = 100)
    private String vesselName;

    @Column(name = "port_of_loading", length = 100)
    private String portOfLoading;

    @Column(name = "port_of_discharge", length = 100)
    private String portOfDischarge;

    @Column(name = "shipment_date")
    private LocalDate shipmentDate;

    @Column(name = "arrival_date")
    private LocalDate arrivalDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "freight_terms", length = 20)
    private FreightTerms freightTerms;

    /** Lieu de paiement du fret lorsque {@code freightTerms} vaut PAYABLE_ELSEWHERE ; toujours nul sinon. */
    @Column(name = "freight_payable_at", length = 100)
    private String freightPayableAt;

    public static BillOfLading create(TransitDossier dossier, BillOfLadingDetails details) {
        BillOfLading bl = new BillOfLading();
        bl.dossier = dossier;
        bl.apply(details);
        return bl;
    }

    public void update(BillOfLadingDetails details) {
        apply(details);
    }

    private void apply(BillOfLadingDetails details) {
        this.blNumber = details.blNumber();
        this.blType = details.blType();
        this.blTypeOther = details.blTypeOther();
        this.shippingCompany = details.shippingCompany();
        this.vesselName = details.vesselName();
        this.portOfLoading = details.portOfLoading();
        this.portOfDischarge = details.portOfDischarge();
        this.shipmentDate = details.shipmentDate();
        this.arrivalDate = details.arrivalDate();
        this.freightTerms = details.freightTerms();
        this.freightPayableAt = details.freightPayableAt();
    }

    public record BillOfLadingDetails(String blNumber, BillOfLadingType blType, String blTypeOther, String shippingCompany,
                                      String vesselName, String portOfLoading, String portOfDischarge,
                                      LocalDate shipmentDate, LocalDate arrivalDate, FreightTerms freightTerms,
                                      String freightPayableAt) {
    }
}
