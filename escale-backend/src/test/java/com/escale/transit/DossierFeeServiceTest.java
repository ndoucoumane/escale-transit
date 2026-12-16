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
import com.escale.transit.dto.request.BadResubmissionRequest;
import com.escale.transit.dto.request.BadReturnRequest;
import com.escale.transit.dto.request.DossierFeeRequest;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.entity.BadReturn;
import com.escale.transit.entity.DossierFee;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.BadReturnIssuer;
import com.escale.transit.enums.BescStatus;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import com.escale.transit.repository.BadReturnRepository;
import com.escale.transit.repository.DossierFeeRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.DossierFeeService;
import com.escale.transit.service.TransitDossierFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Frais : précision du type « autre », cohérence du règlement, suppression réservée aux frais à payer,
 * facture BAD / BSC des dossiers d'import.
 */
class DossierFeeServiceTest {

    private static final LocalDate INVOICED = LocalDate.of(2026, 12, 1);

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CLOSED);
    private final DossierFeeRepository repository = mock(DossierFeeRepository.class);
    private final BadReturnRepository returns = mock(BadReturnRepository.class);
    private final DossierFeeService service = new DossierFeeService(repository, returns,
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
                new BigDecimal("125000"), null, null, null, null, "  Q-2026  001 ", "PAD", INVOICED, null, INVOICED, null,
                null));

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
                null, null, null, "XOF", null, null, null, FeePaymentStatus.PAID, INVOICED, null));
        when(repository.findWithDossierById(paid.getId())).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> service.delete(paid.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.FEE_NOT_DELETABLE);
        verify(repository, never()).delete(any());

        assertThatThrownBy(() -> service.create(closed.getId(), fee(FeeType.ESCORT, FeePaymentStatus.TO_PAY, null, null)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    @Test
    void importBadInvoiceCarriesBadAndBscAmountsAndBescStatus() {
        // Le dossier de test est un import : la facture BAD devient « BAD / BSC », total = BAD + BSC.
        DossierFeeResponse fee = service.create(dossier.getId(), badBsc(new BigDecimal("450000"), new BigDecimal("25000"), null));
        assertThat(fee.amount()).isEqualByComparingTo("475000");
        assertThat(fee.badAmount()).isEqualByComparingTo("450000");
        assertThat(fee.bscAmount()).isEqualByComparingTo("25000");
        assertThat(fee.bescStatus()).isEqualTo(BescStatus.IN_PROGRESS);

        assertThat(service.create(dossier.getId(), badBsc(new BigDecimal("450000"), null, BescStatus.VALIDATED)))
                .satisfies(validated -> {
                    assertThat(validated.amount()).isEqualByComparingTo("450000");
                    assertThat(validated.bscAmount()).isNull();
                    assertThat(validated.bescStatus()).isEqualTo(BescStatus.VALIDATED);
                });

        assertThatThrownBy(() -> service.create(dossier.getId(), badBsc(null, new BigDecimal("25000"), null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("facture BAD");
    }

    @Test
    void badInvoiceOutsideImportAndOtherFeesIgnoreBscDetails() {
        ReflectionTestUtils.setField(dossier, "dossierType", DossierType.EXPORT);
        DossierFeeResponse export = service.create(dossier.getId(), new DossierFeeRequest(FeeType.BAD_INVOICE, null,
                new BigDecimal("300000"), new BigDecimal("1"), new BigDecimal("2"), BescStatus.VALIDATED, null, null,
                null, null, null, null, null, null));
        assertThat(export.amount()).isEqualByComparingTo("300000");
        assertThat(export.badAmount()).isNull();
        assertThat(export.bscAmount()).isNull();
        assertThat(export.bescStatus()).isNull();

        assertThatThrownBy(() -> service.create(dossier.getId(), new DossierFeeRequest(FeeType.PORT_TAX, null, null,
                null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("montant");
    }

    @Test
    void badBscIsReturnedOnceAtATimeThenResubmitted() {
        DossierFee fee = DossierFee.create(dossier, new DossierFee.FeeDetails(FeeType.BAD_INVOICE, null,
                new BigDecimal("475000"), new BigDecimal("450000"), new BigDecimal("25000"), BescStatus.IN_PROGRESS,
                "XOF", null, null, null, FeePaymentStatus.TO_PAY, null, null));
        ReflectionTestUtils.setField(fee, "version", 1L);
        when(repository.findWithDossierById(fee.getId())).thenReturn(Optional.of(fee));
        BadReturnRequest missingInvoice = new BadReturnRequest(INVOICED, BadReturnIssuer.CUSTOMS,
                "  Facture commerciale manquante ");

        service.returnBad(fee.getId(), missingInvoice);
        assertThat(fee.getBescStatus()).isEqualTo(BescStatus.RETURNED);
        verify(returns).save(any(BadReturn.class));
        assertThatThrownBy(() -> service.returnBad(fee.getId(), missingInvoice))
                .extracting("errorCode").isEqualTo(TransitErrorCode.BAD_RETURN_NOT_ALLOWED);

        // « Renvoyé » ne se quitte que par la resoumission, jamais par le formulaire.
        assertThatThrownBy(() -> service.update(fee.getId(), new DossierFeeRequest(FeeType.BAD_INVOICE, null, null,
                new BigDecimal("450000"), null, BescStatus.VALIDATED, null, null, null, null, null, null, null, 1L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("resoumise");

        BadReturn open = BadReturn.create(fee, INVOICED, BadReturnIssuer.CUSTOMS, "Facture commerciale manquante");
        when(returns.findByFeeIdAndResubmittedOnIsNull(fee.getId())).thenReturn(Optional.of(open));
        assertThatThrownBy(() -> service.resubmitBad(fee.getId(), new BadResubmissionRequest(INVOICED.minusDays(1))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("précède le renvoi");
        service.resubmitBad(fee.getId(), new BadResubmissionRequest(INVOICED.plusDays(1)));
        assertThat(open.getResubmittedOn()).isEqualTo(INVOICED.plusDays(1));
        assertThat(fee.getBescStatus()).isEqualTo(BescStatus.IN_PROGRESS);
    }

    @Test
    void onlyAnImportBadBscInProgressCanBeReturned() {
        DossierFee handling = DossierFee.create(dossier, new DossierFee.FeeDetails(FeeType.HANDLING, null,
                BigDecimal.TEN, null, null, null, "XOF", null, null, null, FeePaymentStatus.TO_PAY, null, null));
        when(repository.findWithDossierById(handling.getId())).thenReturn(Optional.of(handling));
        assertThatThrownBy(() -> service.returnBad(handling.getId(),
                new BadReturnRequest(INVOICED, BadReturnIssuer.COSEC, "Manque")))
                .extracting("errorCode").isEqualTo(TransitErrorCode.BAD_RETURN_NOT_ALLOWED);
        assertThatThrownBy(() -> service.resubmitBad(handling.getId(), new BadResubmissionRequest(INVOICED)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.BAD_RETURN_NOT_ALLOWED);

        assertThatThrownBy(() -> service.create(dossier.getId(), badBsc(new BigDecimal("1"), null, BescStatus.RETURNED)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("motif");
    }

    private static DossierFeeRequest badBsc(BigDecimal bad, BigDecimal bsc, BescStatus besc) {
        return new DossierFeeRequest(FeeType.BAD_INVOICE, null, null, bad, bsc, besc, null, null, null, null, null,
                null, null, null);
    }

    private static DossierFeeRequest fee(FeeType type, FeePaymentStatus status, LocalDate feeDate, LocalDate paidDate) {
        return new DossierFeeRequest(type, null, new BigDecimal("50000"), null, null, null, "xof", null, null, feeDate,
                status, paidDate, null, null);
    }
}
