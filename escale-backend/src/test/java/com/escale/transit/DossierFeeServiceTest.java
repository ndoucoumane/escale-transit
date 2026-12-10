package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import com.escale.common.exception.ValidationException;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.transit.dto.request.DossierFeeRequest;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.entity.DossierFee;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import com.escale.transit.repository.DossierFeeRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.DossierFeeService;
import com.escale.transit.service.TransitDossierFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Frais : précision du type « autre », cohérence du règlement, suppression réservée aux frais à payer. */
class DossierFeeServiceTest {

    private static final LocalDate INVOICED = LocalDate.of(2026, 12, 1);

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CLOSED);
    private final DossierFeeRepository repository = mock(DossierFeeRepository.class);
    private final DossierFeeService service = new DossierFeeService(repository,
            new TransitDossierFinder(dossierRepository), new MutableClock(TestEntities.NOW), ZoneId.of("Africa/Dakar"));

    @BeforeEach
    void setUp() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
        when(repository.saveAndFlush(any(DossierFee.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createDefaultsToUnpaidXofAndDiscardsPaidDate() {
        DossierFeeResponse fee = service.create(dossier.getId(), new DossierFeeRequest(FeeType.PORT_TAX, "ignorée",
                new BigDecimal("125000"), null, "  Q-2026  001 ", "PAD", INVOICED, null, INVOICED, null, null));

        assertThat(fee.currency()).isEqualTo("XOF");
        assertThat(fee.paymentStatus()).isEqualTo(FeePaymentStatus.TO_PAY);
        assertThat(fee.paidDate()).isNull();
        assertThat(fee.feeTypeOther()).isNull();
        assertThat(fee.reference()).isEqualTo("Q-2026 001");
        assertThat(fee.deletable()).isTrue();
    }

    @Test
    void otherTypeRequiresPrecision() {
        assertThatThrownBy(() -> service.create(dossier.getId(), fee(FeeType.OTHER, FeePaymentStatus.TO_PAY, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Précisez la nature du frais");
    }

    @Test
    void paidFeeNeedsAPlausiblePaymentDate() {
        assertThatThrownBy(() -> service.create(dossier.getId(), fee(FeeType.BSC, FeePaymentStatus.PAID, INVOICED, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("date de paiement");
        assertThatThrownBy(() -> service.create(dossier.getId(),
                fee(FeeType.BSC, FeePaymentStatus.PAID, INVOICED, INVOICED.minusDays(1))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("précède");
        assertThatThrownBy(() -> service.create(dossier.getId(),
                fee(FeeType.BSC, FeePaymentStatus.PAID, INVOICED, LocalDate.of(2026, 12, 31))))
                .isInstanceOf(ValidationException.class);

        assertThat(service.create(dossier.getId(), fee(FeeType.BSC, FeePaymentStatus.PAID, INVOICED, INVOICED)).deletable())
                .isFalse();
    }

    @Test
    void paidFeeAndClosedDossierCannotBeChanged() {
        DossierFee paid = DossierFee.create(dossier, new DossierFee.FeeDetails(FeeType.HANDLING, null, BigDecimal.TEN,
                "XOF", null, null, null, FeePaymentStatus.PAID, INVOICED, null));
        when(repository.findWithDossierById(paid.getId())).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> service.delete(paid.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.FEE_NOT_DELETABLE);
        verify(repository, never()).delete(any());

        assertThatThrownBy(() -> service.create(closed.getId(), fee(FeeType.ESCORT, FeePaymentStatus.TO_PAY, null, null)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    private static DossierFeeRequest fee(FeeType type, FeePaymentStatus status, LocalDate feeDate, LocalDate paidDate) {
        return new DossierFeeRequest(type, null, new BigDecimal("50000"), "xof", null, null, feeDate, status, paidDate,
                null, null);
    }
}
