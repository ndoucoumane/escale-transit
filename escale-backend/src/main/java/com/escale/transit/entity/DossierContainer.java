package com.escale.transit.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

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

    @Column(name = "discharge_date")
    private LocalDate dischargeDate;

    @Column(name = "demurrage_free_days")
    private Integer demurrageFreeDays;

    @Column(name = "demurrage_daily_rate", precision = 15, scale = 2)
    private BigDecimal demurrageDailyRate;

    @Column(name = "port_exit_date")
    private LocalDate portExitDate;

    @Column(name = "detention_free_days")
    private Integer detentionFreeDays;

    @Column(name = "detention_daily_rate", precision = 15, scale = 2)
    private BigDecimal detentionDailyRate;

    @Column(name = "empty_return_date")
    private LocalDate emptyReturnDate;

    public static DossierContainer attach(TransitDossier dossier, Container container, LoadDetails details,
                                          FreeTimeDetails freeTime) {
        DossierContainer association = new DossierContainer();
        association.dossier = dossier;
        association.container = container;
        association.apply(details);
        association.apply(freeTime);
        return association;
    }

    public void update(LoadDetails details, FreeTimeDetails freeTime) {
        apply(details);
        apply(freeTime);
    }

    private void apply(FreeTimeDetails freeTime) {
        this.dischargeDate = freeTime.dischargeDate();
        this.demurrageFreeDays = freeTime.demurrageFreeDays();
        this.demurrageDailyRate = freeTime.demurrageDailyRate();
        this.portExitDate = freeTime.portExitDate();
        this.detentionFreeDays = freeTime.detentionFreeDays();
        this.detentionDailyRate = freeTime.detentionDailyRate();
        this.emptyReturnDate = freeTime.emptyReturnDate();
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

    /** Franchise accordée par la compagnie maritime et dates réelles du conteneur (saisie manuelle). */
    public record FreeTimeDetails(LocalDate dischargeDate, Integer demurrageFreeDays, BigDecimal demurrageDailyRate,
                                  LocalDate portExitDate, Integer detentionFreeDays, BigDecimal detentionDailyRate,
                                  LocalDate emptyReturnDate) {
    }
}
