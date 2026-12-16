package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ValidationException;
import com.escale.transit.dto.request.AirWaybillRequest;
import com.escale.transit.dto.response.AirWaybillResponse;
import com.escale.transit.entity.AirWaybill;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.AirWaybillType;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.repository.AirWaybillRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.AirWaybillService;
import com.escale.transit.service.TransitDossierFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** LTA : unicité au sein du dossier, numéros normalisés, dates et poids cohérents, dossier terminé. */
class AirWaybillServiceTest {

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);
    private final AirWaybillRepository repository = mock(AirWaybillRepository.class);
    private final AirWaybillService service = new AirWaybillService(repository, finder);

    @BeforeEach
    void dossiers() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
        when(repository.saveAndFlush(any(AirWaybill.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void numbersAreNormalisedAndTextCollapsed() {
        AirWaybillResponse awb = service.create(dossier.getId(), new AirWaybillRequest(" 057 1234 5675 ",
                AirWaybillType.MASTER, "  Air   France ", " af 718 ", "CDG", "DSS", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2), 12, new BigDecimal("350.50"), new BigDecimal("420"), null));

        assertThat(awb.awbNumber()).isEqualTo("05712345675");
        assertThat(awb.airline()).isEqualTo("Air France");
        assertThat(awb.flightNumber()).isEqualTo("AF718");
        assertThat(awb.packageCount()).isEqualTo(12);
        assertThat(awb.chargeableWeightKg()).isEqualByComparingTo("420");
    }

    @Test
    void duplicateWithinDossierIsRejected() {
        when(repository.existsByDossierIdAndAwbNumber(dossier.getId(), "057-12345675")).thenReturn(true);

        assertThatThrownBy(() -> service.create(dossier.getId(), awb("057-12345675", null, null)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("057-12345675");
    }

    @Test
    void arrivalBeforeFlightAndChargeableBelowGrossWeightAreRejected() {
        assertThatThrownBy(() -> service.create(dossier.getId(), new AirWaybillRequest("057-1", AirWaybillType.MASTER,
                null, null, null, null, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1), null, null, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("date d'arrivée");

        assertThatThrownBy(() -> service.create(dossier.getId(), awb("057-2", new BigDecimal("500"), new BigDecimal("499.99"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("poids taxable");
        // Poids taxable égal au poids brut : marchandise dense, cas courant.
        assertThat(service.create(dossier.getId(), awb("057-3", new BigDecimal("500"), new BigDecimal("500")))
                .chargeableWeightKg()).isEqualByComparingTo("500");
    }

    @Test
    void flightNumberAcceptsOnlyLettersAndDigits() {
        assertThatThrownBy(() -> service.create(dossier.getId(), new AirWaybillRequest("057-4", AirWaybillType.HOUSE,
                null, "AF-718", null, null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("lettres et les chiffres");
    }

    @Test
    void updateRequiresVersion() {
        assertThatThrownBy(() -> service.update(dossier.getId(), awb("057-5", null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("version");
    }

    @Test
    void airWaybillOfClosedDossierCannotBeAddedNorDeleted() {
        assertThatThrownBy(() -> service.create(closed.getId(), awb("057-6", null, null)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);

        AirWaybill awb = AirWaybill.create(closed, new AirWaybill.AirWaybillDetails(
                "057-7", AirWaybillType.MASTER, null, null, null, null, null, null, null, null, null));
        when(repository.findWithDossierById(awb.getId())).thenReturn(Optional.of(awb));
        assertThatThrownBy(() -> service.delete(awb.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    private static AirWaybillRequest awb(String number, BigDecimal gross, BigDecimal chargeable) {
        return new AirWaybillRequest(number, AirWaybillType.MASTER, "Air France", null, null, null, null, null, null,
                gross, chargeable, null);
    }
}
