package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ValidationException;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.transit.dto.request.AttachContainerRequest;
import com.escale.transit.dto.request.BillOfLadingRequest;
import com.escale.transit.dto.response.BillOfLadingResponse;
import com.escale.transit.dto.request.CustomsDeclarationRequest;
import com.escale.transit.dto.response.CustomsDeclarationResponse;
import com.escale.transit.dto.response.DossierContainerResponse;
import com.escale.transit.entity.BillOfLading;
import com.escale.transit.entity.Container;
import com.escale.transit.entity.CustomsDeclaration;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.ContainerType;
import com.escale.transit.enums.CustomsStatus;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.FreightTerms;
import com.escale.transit.repository.BillOfLadingRepository;
import com.escale.transit.repository.ContainerRepository;
import com.escale.transit.repository.CustomsDeclarationRepository;
import com.escale.transit.repository.DossierContainerRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.BillOfLadingService;
import com.escale.transit.service.ContainerService;
import com.escale.transit.service.CustomsDeclarationService;
import com.escale.transit.service.TransitDossierFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Connaissements : unicité au sein du dossier, cohérence des dates, dossier terminé. */
class BillOfLadingServiceTest {

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);

    @BeforeEach
    void dossiers() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
    }


    private final BillOfLadingRepository repository = mock(BillOfLadingRepository.class);
    private final BillOfLadingService service = new BillOfLadingService(repository, finder);

    @Test
    void duplicateWithinDossierAndIncoherentDatesAreRejected() {
        when(repository.existsByDossierIdAndBlNumber(dossier.getId(), "MEDU123")).thenReturn(true);
        assertThatThrownBy(() -> service.create(dossier.getId(), bl("medu 123", null, null)))
                .isInstanceOf(DuplicateResourceException.class);

        assertThatThrownBy(() -> service.create(dossier.getId(),
                bl("MEDU124", LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void updateRequiresVersion() {
        assertThatThrownBy(() -> service.update(dossier.getId(), bl("MEDU123", null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("version");
    }

    @Test
    void blOfClosedDossierCannotBeDeleted() {
        BillOfLading bl = BillOfLading.create(closed, new BillOfLading.BillOfLadingDetails(
                "MEDU1", BillOfLadingType.MASTER, null, null, null, null, null, null, null, null, null));
        when(repository.findWithDossierById(bl.getId())).thenReturn(Optional.of(bl));

        assertThatThrownBy(() -> service.delete(bl.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    @Test
    void otherTypeRequiresPrecisionWhichStandardTypesDiscard() {
        assertThatThrownBy(() -> service.create(dossier.getId(), typed("MEDU125", BillOfLadingType.OTHER, "   ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Précisez le type de connaissement");

        when(repository.saveAndFlush(any(BillOfLading.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.create(dossier.getId(), typed("MEDU126", BillOfLadingType.OTHER, "  Sea   Waybill ")).blTypeOther())
                .isEqualTo("Sea Waybill");
        // Une précision envoyée avec un type standard (ex. retour d'OTHER à MASTER) est effacée.
        assertThat(service.create(dossier.getId(), typed("MEDU127", BillOfLadingType.MASTER, "Sea Waybill")).blTypeOther())
                .isNull();
    }

    @Test
    void payableElsewhereRequiresPlaceWhichOtherTermsDiscard() {
        assertThatThrownBy(() -> service.create(dossier.getId(), freight("MEDU128", FreightTerms.PAYABLE_ELSEWHERE, " ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("lieu de paiement du fret");

        when(repository.saveAndFlush(any(BillOfLading.class))).thenAnswer(invocation -> invocation.getArgument(0));
        BillOfLadingResponse elsewhere = service.create(dossier.getId(),
                freight("MEDU129", FreightTerms.PAYABLE_ELSEWHERE, "  Paris  "));
        assertThat(elsewhere.freightTerms()).isEqualTo(FreightTerms.PAYABLE_ELSEWHERE);
        assertThat(elsewhere.freightPayableAt()).isEqualTo("Paris");
        assertThat(service.create(dossier.getId(), freight("MEDU130", FreightTerms.COLLECT, "Paris")).freightPayableAt())
                .isNull();
    }

    private BillOfLadingRequest bl(String number, LocalDate shipment, LocalDate arrival) {
        return new BillOfLadingRequest(number, BillOfLadingType.MASTER, null, "MSC", null, null, null, shipment, arrival,
                null, null, null);
    }

    private BillOfLadingRequest typed(String number, BillOfLadingType type, String precision) {
        return new BillOfLadingRequest(number, type, precision, "MSC", null, null, null, null, null, null, null, null);
    }

    private BillOfLadingRequest freight(String number, FreightTerms terms, String payableAt) {
        return new BillOfLadingRequest(number, BillOfLadingType.MASTER, null, "MSC", null, null, null, null, null,
                terms, payableAt, null);
    }
}
