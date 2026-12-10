package com.escale.transit.entity;

import java.math.BigDecimal;

import com.escale.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Rattachement d'un conteneur à un dossier, avec les informations propres à cette opération. */
@Getter
@Entity
@Table(name = "dossier_container")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DossierContainer extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "container_id", nullable = false, updatable = false)
    private Container container;

    @Column(name = "seal_number", length = 50)
    private String sealNumber;

    @Column(name = "goods_description", length = 1000)
    private String goodsDescription;

    @Column(name = "gross_weight_kg", precision = 12, scale = 2)
    private BigDecimal grossWeightKg;

    @Column(name = "package_count")
    private Integer packageCount;

    public static DossierContainer attach(TransitDossier dossier, Container container, LoadDetails details) {
        DossierContainer association = new DossierContainer();
        association.dossier = dossier;
        association.container = container;
        association.apply(details);
        return association;
    }

    public void update(LoadDetails details) {
        apply(details);
    }

    private void apply(LoadDetails details) {
        this.sealNumber = details.sealNumber();
        this.goodsDescription = details.goodsDescription();
        this.grossWeightKg = details.grossWeightKg();
        this.packageCount = details.packageCount();
    }

    /** Chargement du conteneur pour cette opération. */
    public record LoadDetails(String sealNumber, String goodsDescription, BigDecimal grossWeightKg,
                              Integer packageCount) {
    }
}
