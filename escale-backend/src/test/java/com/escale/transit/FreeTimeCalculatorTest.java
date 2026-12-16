package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.escale.support.MutableClock;
import com.escale.transit.dto.response.FreeTimeResponse;
import com.escale.transit.entity.Container;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.enums.ContainerType;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.FreeTimeStatus;
import com.escale.transit.service.FreeTimeCalculator;
import org.junit.jupiter.api.Test;

/** Franchise : le jour de départ compte, la date du jour compte comme jour facturé une fois la franchise dépassée. */
class FreeTimeCalculatorTest {

    private static final LocalDate MARCH_1 = LocalDate.of(2026, 3, 1);
    private static final BigDecimal RATE = new BigDecimal("25000");

    private final MutableClock clock = new MutableClock(Instant.parse("2026-03-01T08:00:00Z"));
    private final FreeTimeCalculator calculator = new FreeTimeCalculator(clock, ZoneId.of("Africa/Dakar"), 3);

    @Test
    void dischargeDayIsTheFirstFreeDay() {
        // Débarqué le 1er mars avec 10 jours : dernier jour gratuit le 10 mars.
        assertThat(demurrage(MARCH_1, 10, null).lastFreeDay()).isEqualTo(LocalDate.of(2026, 3, 10));
    }

    @Test
    void exitWithinFreeTimeCostsNothing() {
        FreeTimeResponse result = demurrage(MARCH_1, 10, LocalDate.of(2026, 3, 8));
        assertThat(result.status()).isEqualTo(FreeTimeStatus.ENDED_IN_TIME);
        assertThat(result.daysExceeded()).isZero();
        assertThat(result.penaltyAmount()).isEqualByComparingTo("0");

        assertThat(demurrage(MARCH_1, 10, LocalDate.of(2026, 3, 10)).status()).isEqualTo(FreeTimeStatus.ENDED_IN_TIME);
    }

    @Test
    void exitAfterFreeTimeIsBilledPerDay() {
        // Sorti le 15 mars : 5 jours hors franchise à 25 000 FCFA = 125 000 FCFA.
        FreeTimeResponse result = demurrage(MARCH_1, 10, LocalDate.of(2026, 3, 15));
        assertThat(result.status()).isEqualTo(FreeTimeStatus.ENDED_LATE);
        assertThat(result.daysExceeded()).isEqualTo(5);
        assertThat(result.daysRemaining()).isNull();
        assertThat(result.penaltyAmount()).isEqualByComparingTo("125000");
    }

    @Test
    void runningFreeTimeWarnsWithinThreeDaysThenCountsPenalties() {
        clock.setInstant(Instant.parse("2026-03-06T10:00:00Z"));
        assertThat(demurrage(MARCH_1, 10, null)).extracting(FreeTimeResponse::status, FreeTimeResponse::daysRemaining)
                .containsExactly(FreeTimeStatus.RUNNING, 4);

        clock.setInstant(Instant.parse("2026-03-07T10:00:00Z"));
        assertThat(demurrage(MARCH_1, 10, null)).extracting(FreeTimeResponse::status, FreeTimeResponse::daysRemaining)
                .containsExactly(FreeTimeStatus.EXPIRING, 3);

        clock.setInstant(Instant.parse("2026-03-10T23:59:00Z"));
        assertThat(demurrage(MARCH_1, 10, null)).extracting(FreeTimeResponse::status, FreeTimeResponse::daysRemaining)
                .containsExactly(FreeTimeStatus.EXPIRING, 0);

        clock.setInstant(Instant.parse("2026-03-13T10:00:00Z"));
        FreeTimeResponse exceeded = demurrage(MARCH_1, 10, null);
        assertThat(exceeded.status()).isEqualTo(FreeTimeStatus.EXCEEDED);
        assertThat(exceeded.daysExceeded()).isEqualTo(3);
        assertThat(exceeded.penaltyAmount()).isEqualByComparingTo("75000");
    }

    @Test
    void zeroFreeDaysBillsFromTheFirstDay() {
        FreeTimeResponse result = demurrage(MARCH_1, 0, MARCH_1);
        assertThat(result.daysExceeded()).isEqualTo(1);
    }

    @Test
    void missingStartOrFreeDaysIsNotTracked() {
        assertThat(demurrage(null, 10, null).status()).isEqualTo(FreeTimeStatus.NOT_TRACKED);
        assertThat(demurrage(MARCH_1, null, null).status()).isEqualTo(FreeTimeStatus.NOT_TRACKED);
    }

    @Test
    void detentionRunsFromPortExitToEmptyReturnWithoutRateGivesNoAmount() {
        DossierContainer container = container(new DossierContainer.FreeTimeDetails(MARCH_1, 10, RATE,
                LocalDate.of(2026, 3, 9), 7, null, LocalDate.of(2026, 3, 20)));
        FreeTimeResponse detention = calculator.detention(container);
        assertThat(detention.lastFreeDay()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(detention.daysExceeded()).isEqualTo(5);
        assertThat(detention.penaltyAmount()).isNull();
    }

    private FreeTimeResponse demurrage(LocalDate discharge, Integer freeDays, LocalDate exit) {
        return calculator.demurrage(container(
                new DossierContainer.FreeTimeDetails(discharge, freeDays, RATE, exit, null, null, null)));
    }

    private static DossierContainer container(DossierContainer.FreeTimeDetails freeTime) {
        return DossierContainer.attach(TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS),
                Container.register("CSQU3054383", ContainerType.DRY, (short) 20, null, null),
                new DossierContainer.LoadDetails(null, null, null, null), freeTime);
    }
}
