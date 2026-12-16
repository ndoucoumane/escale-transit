package com.escale.transit.entity;

import java.math.BigDecimal;

import com.escale.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Franchise habituelle d'une compagnie maritime, utilisée pour préremplir celle des conteneurs. */
@Getter
@Entity
@Table(name = "shipping_line_free_time")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShippingLineFreeTime extends AuditableEntity {

    @Column(name = "shipping_line", nullable = false, length = 100)
    private String shippingLine;

    @Column(name = "demurrage_free_days", nullable = false)
    private Integer demurrageFreeDays;

    @Column(name = "demurrage_daily_rate", precision = 15, scale = 2)
    private BigDecimal demurrageDailyRate;

    @Column(name = "detention_free_days", nullable = false)
    private Integer detentionFreeDays;

    @Column(name = "detention_daily_rate", precision = 15, scale = 2)
    private BigDecimal detentionDailyRate;

    @Column(name = "notes", length = 500)
    private String notes;

    public static ShippingLineFreeTime create(Terms terms) {
        ShippingLineFreeTime line = new ShippingLineFreeTime();
        line.apply(terms);
        return line;
    }

    public void update(Terms terms) {
        apply(terms);
    }

    private void apply(Terms terms) {
        this.shippingLine = terms.shippingLine();
        this.demurrageFreeDays = terms.demurrageFreeDays();
        this.demurrageDailyRate = terms.demurrageDailyRate();
        this.detentionFreeDays = terms.detentionFreeDays();
        this.detentionDailyRate = terms.detentionDailyRate();
        this.notes = terms.notes();
    }

    /** Conditions de franchise de l'armateur (jours gratuits et tarifs journaliers en FCFA). */
    public record Terms(String shippingLine, Integer demurrageFreeDays, BigDecimal demurrageDailyRate,
                        Integer detentionFreeDays, BigDecimal detentionDailyRate, String notes) {
    }
}
