package com.escale.transit.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import com.escale.transit.dto.response.FreeTimeResponse;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.enums.FreeTimeStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Franchise des conteneurs : date limite, jours restants ou dépassés et pénalités estimées.
 *
 * <p>Le jour de départ compte comme premier jour de franchise : débarqué le 1er mars avec 10 jours,
 * le dernier jour gratuit est le 10 mars ; sorti le 15, 5 jours sont facturés. Une période encore
 * ouverte est évaluée à la date du jour, qui compte alors comme jour facturé si la franchise est dépassée.
 */
@Component
public class FreeTimeCalculator {

    private final Clock clock;
    private final ZoneId businessZone;
    private final int warningDays;

    public FreeTimeCalculator(Clock clock, ZoneId businessZone,
                              @Value("${escale.transit.free-time.warning-days:3}") int warningDays) {
        this.clock = clock;
        this.businessZone = businessZone;
        this.warningDays = warningDays;
    }

    /** Surestaries : du débarquement à la sortie du port. */
    public FreeTimeResponse demurrage(DossierContainer container) {
        return compute(container.getDischargeDate(), container.getDemurrageFreeDays(),
                container.getDemurrageDailyRate(), container.getPortExitDate());
    }

    /** Détention : de la sortie du port au retour à vide. */
    public FreeTimeResponse detention(DossierContainer container) {
        return compute(container.getPortExitDate(), container.getDetentionFreeDays(),
                container.getDetentionDailyRate(), container.getEmptyReturnDate());
    }

    FreeTimeResponse compute(LocalDate start, Integer freeDays, BigDecimal dailyRate, LocalDate end) {
        if (start == null || freeDays == null) {
            return FreeTimeResponse.NOT_TRACKED;
        }
        LocalDate lastFreeDay = start.plusDays(freeDays - 1L);
        if (end != null) {
            int exceeded = (int) Math.max(0, ChronoUnit.DAYS.between(lastFreeDay, end));
            return new FreeTimeResponse(exceeded > 0 ? FreeTimeStatus.ENDED_LATE : FreeTimeStatus.ENDED_IN_TIME,
                    lastFreeDay, null, exceeded, penalty(dailyRate, exceeded));
        }
        int remaining = (int) ChronoUnit.DAYS.between(today(), lastFreeDay);
        if (remaining < 0) {
            return new FreeTimeResponse(FreeTimeStatus.EXCEEDED, lastFreeDay, null, -remaining,
                    penalty(dailyRate, -remaining));
        }
        return new FreeTimeResponse(remaining <= warningDays ? FreeTimeStatus.EXPIRING : FreeTimeStatus.RUNNING,
                lastFreeDay, remaining, 0, penalty(dailyRate, 0));
    }

    public LocalDate today() {
        return clock.instant().atZone(businessZone).toLocalDate();
    }

    private static BigDecimal penalty(BigDecimal dailyRate, int days) {
        return dailyRate == null ? null : dailyRate.multiply(BigDecimal.valueOf(days));
    }
}
