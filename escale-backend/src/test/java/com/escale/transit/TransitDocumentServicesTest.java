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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Règles des éléments rattachés à un dossier : déclarations, BL, conteneurs. */
class TransitDocumentServicesTest {

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);

    @BeforeEach
    void dossiers() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
    }

    @Nested
    class Declarations {

        private final CustomsDeclarationRepository repository = mock(CustomsDeclarationRepository.class);
        private final CustomsDeclarationService service = new CustomsDeclarationService(repository, finder,
                new MutableClock(TestEntities.NOW), ZoneId.of("Africa/Dakar"));

        @BeforeEach
        void save() {
            when(repository.saveAndFlush(any(CustomsDeclaration.class))).thenAnswer(invocation -> invocation.getArgument(0));
        }

        @Test
        void createNormalizesAndDefaultsToDraft() {
            CustomsDeclarationResponse declaration = service.create(dossier.getId(), new CustomsDeclarationRequest(
                    " 10s 2026 / 12345 ", null, " Dakar   Port ", "c100", null, null, null));

            assertThat(declaration.declarationNumber()).isEqualTo("10S2026/12345");
            assertThat(declaration.customsOffice()).isEqualTo("DAKAR PORT");
            assertThat(declaration.customsRegime()).isEqualTo("C100");
            assertThat(declaration.customsStatus()).isEqualTo(CustomsStatus.DRAFT);
            assertThat(declaration.deletable()).isTrue();
        }

        @Test
        void duplicateNumberInSameOfficeIsRejected() {
            when(repository.existsByCustomsOfficeAndDeclarationNumber("DAKAR PORT", "D-1")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dossier.getId(),
                    new CustomsDeclarationRequest("d-1", null, "dakar port", null, null, null, null)))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        void futureDateInvalidCharactersAndClosedDossierAreRejected() {
            assertThatThrownBy(() -> service.create(dossier.getId(), new CustomsDeclarationRequest(
                    "D-1", LocalDate.of(2026, 12, 31), "Dakar", null, null, null, null)))
                    .isInstanceOf(ValidationException.class);
            assertThatThrownBy(() -> service.create(dossier.getId(), new CustomsDeclarationRequest(
                    "D#1", null, "Dakar", null, null, null, null)))
                    .isInstanceOf(ValidationException.class);
            assertThatThrownBy(() -> service.create(closed.getId(), new CustomsDeclarationRequest(
                    "D-1", null, "Dakar", null, null, null, null)))
                    .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
        }

        @Test
        void lodgedDeclarationCannotBeDeleted() {
            CustomsDeclaration lodged = CustomsDeclaration.create(dossier, new CustomsDeclaration.DeclarationDetails(
                    "D-1", null, "DAKAR", null, CustomsStatus.LODGED, null, null));
            when(repository.findWithDossierById(lodged.getId())).thenReturn(Optional.of(lodged));

            assertThatThrownBy(() -> service.delete(lodged.getId()))
                    .extracting("errorCode").isEqualTo(TransitErrorCode.DECLARATION_NOT_DELETABLE);
            verify(repository, never()).delete(any());
        }
    }

    @Nested
    class BillsOfLading {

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
                    "MEDU1", BillOfLadingType.MASTER, null, null, null, null, null, null));
            when(repository.findWithDossierById(bl.getId())).thenReturn(Optional.of(bl));

            assertThatThrownBy(() -> service.delete(bl.getId()))
                    .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
        }

        private BillOfLadingRequest bl(String number, LocalDate shipment, LocalDate arrival) {
            return new BillOfLadingRequest(number, BillOfLadingType.MASTER, "MSC", null, null, null, shipment, arrival, null);
        }
    }

    @Nested
    class Containers {

        private final ContainerRepository containerRepository = mock(ContainerRepository.class);
        private final DossierContainerRepository associationRepository = mock(DossierContainerRepository.class);
        private final ContainerService service = new ContainerService(containerRepository, associationRepository, finder, true);

        @BeforeEach
        void save() {
            when(containerRepository.save(any(Container.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(associationRepository.saveAndFlush(any(DossierContainer.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(associationRepository.findOtherDossiersUsing(any(), any(), any())).thenReturn(List.of());
        }

        @Test
        void unknownContainerIsRegisteredWithTypeAndSize() {
            when(containerRepository.lockByContainerNumber("CSQU3054383")).thenReturn(Optional.empty());

            DossierContainerResponse association = service.attach(dossier.getId(), request("csqu305438-3",
                    ContainerType.DRY, 20, new BigDecimal("12000")));

            assertThat(association.container().containerNumber()).isEqualTo("CSQU3054383");
            assertThat(association.container().sizeFeet()).isEqualTo(20);

            assertThatThrownBy(() -> service.attach(dossier.getId(), request("CSQU3054383", null, null, null)))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("type et la taille");
        }

        @Test
        void existingContainerIsReusedButNeverSilentlyChanged() {
            Container known = Container.register("CSQU3054383", ContainerType.REEFER, (short) 40, null, new BigDecimal("30000"));
            when(containerRepository.lockByContainerNumber("CSQU3054383")).thenReturn(Optional.of(known));

            assertThatThrownBy(() -> service.attach(dossier.getId(), request("CSQU3054383", ContainerType.DRY, null, null)))
                    .extracting("errorCode").isEqualTo(TransitErrorCode.CONTAINER_MISMATCH);

            DossierContainerResponse ok = service.attach(dossier.getId(), request("CSQU3054383", null, null, new BigDecimal("25000")));
            assertThat(ok.container().containerType()).isEqualTo(ContainerType.REEFER);
        }

        @Test
        void containerInAnotherOngoingDossierIsRefused() {
            Container known = Container.register("CSQU3054383", ContainerType.DRY, (short) 20, null, null);
            when(containerRepository.lockByContainerNumber("CSQU3054383")).thenReturn(Optional.of(known));
            when(associationRepository.findOtherDossiersUsing(eq(known.getId()), eq(dossier.getId()), any()))
                    .thenReturn(List.of("ESC-2026-00042"));

            assertThatThrownBy(() -> service.attach(dossier.getId(), request("CSQU3054383", null, null, null)))
                    .extracting("errorCode").isEqualTo(TransitErrorCode.CONTAINER_IN_USE);
        }

        @Test
        void grossWeightCannotExceedMaxWeightAndSizeMustBeStandard() {
            Container known = Container.register("CSQU3054383", ContainerType.DRY, (short) 20, null, new BigDecimal("24000"));
            when(containerRepository.lockByContainerNumber("CSQU3054383")).thenReturn(Optional.of(known));
            assertThatThrownBy(() -> service.attach(dossier.getId(), request("CSQU3054383", null, null, new BigDecimal("25000"))))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("masse maximale");

            when(containerRepository.lockByContainerNumber("MSKU9070323")).thenReturn(Optional.empty());
            assertThatThrownBy(() -> service.attach(dossier.getId(), request("MSKU9070323", ContainerType.DRY, 30, null)))
                    .isInstanceOf(ValidationException.class);
            verify(containerRepository, never()).save(any());
        }

        private AttachContainerRequest request(String number, ContainerType type, Integer size, BigDecimal grossWeight) {
            return new AttachContainerRequest(number, type, size, null, null, "sl-001", "Riz", grossWeight, 400);
        }
    }
}
