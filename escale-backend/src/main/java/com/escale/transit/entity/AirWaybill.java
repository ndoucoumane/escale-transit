package com.escale.transit.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.AirWaybillType;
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

/** Lettre de transport aérien (LTA, Air Waybill) rattachée à un dossier : l'équivalent aérien du BL. */
@Getter
@Entity
@Table(name = "air_waybill")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AirWaybill extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @Column(name = "awb_number", nullable = false, length = 50)
    private String awbNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "awb_type", nullable = false, length = 10)
    private AirWaybillType awbType;

    @Column(name = "airline", length = 100)
    private String airline;

    @Column(name = "flight_number", length = 20)
    private String flightNumber;

    @Column(name = "airport_of_departure", length = 100)
    private String airportOfDeparture;

    @Column(name = "airport_of_destination", length = 100)
    private String airportOfDestination;

    @Column(name = "flight_date")
    private LocalDate flightDate;

    @Column(name = "arrival_date")
    private LocalDate arrivalDate;

    @Column(name = "package_count")
    private Integer packageCount;

    @Column(name = "gross_weight_kg", precision = 12, scale = 2)
    private BigDecimal grossWeightKg;

    /** Poids facturé par la compagnie : le plus élevé du poids brut et du poids volumétrique. */
    @Column(name = "chargeable_weight_kg", precision = 12, scale = 2)
    private BigDecimal chargeableWeightKg;

    public static AirWaybill create(TransitDossier dossier, AirWaybillDetails details) {
        AirWaybill awb = new AirWaybill();
        awb.dossier = dossier;
        awb.apply(details);
        return awb;
    }

    public void update(AirWaybillDetails details) {
        apply(details);
    }

    private void apply(AirWaybillDetails details) {
        this.awbNumber = details.awbNumber();
        this.awbType = details.awbType();
        this.airline = details.airline();
        this.flightNumber = details.flightNumber();
        this.airportOfDeparture = details.airportOfDeparture();
        this.airportOfDestination = details.airportOfDestination();
        this.flightDate = details.flightDate();
        this.arrivalDate = details.arrivalDate();
        this.packageCount = details.packageCount();
        this.grossWeightKg = details.grossWeightKg();
        this.chargeableWeightKg = details.chargeableWeightKg();
    }

    public record AirWaybillDetails(String awbNumber, AirWaybillType awbType, String airline, String flightNumber,
                                    String airportOfDeparture, String airportOfDestination, LocalDate flightDate,
                                    LocalDate arrivalDate, Integer packageCount, BigDecimal grossWeightKg,
                                    BigDecimal chargeableWeightKg) {
    }
}
