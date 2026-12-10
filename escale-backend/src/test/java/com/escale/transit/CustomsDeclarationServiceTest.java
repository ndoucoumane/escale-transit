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
import com.escale.transit.enums.CustomsCircuit;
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
import org.junit.jupiter.api.Test;

/** Déclarations en douane : normalisation, unicité par bureau, suppression réservée aux brouillons. */
class CustomsDeclarationServiceTest {

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);

    @BeforeEach
    void dossiers() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
    }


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
                " 10s 2026 / 12345 ", null, " Dakar   Port ", "c100", null, null, null, null));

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
                new CustomsDeclarationRequest("d-1", null, "dakar port", null, null, null, null, null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void futureDateInvalidCharactersAndClosedDossierAreRejected() {
        assertThatThrownBy(() -> service.create(dossier.getId(), new CustomsDeclarationRequest(
                "D-1", LocalDate.of(2026, 12, 31), "Dakar", null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.create(dossier.getId(), new CustomsDeclarationRequest(
                "D#1", null, "Dakar", null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.create(closed.getId(), new CustomsDeclarationRequest(
                "D-1", null, "Dakar", null, null, null, null, null)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    @Test
    void lodgedDeclarationCannotBeDeleted() {
        CustomsDeclaration lodged = CustomsDeclaration.create(dossier, new CustomsDeclaration.DeclarationDetails(
                "D-1", null, "DAKAR", null, CustomsStatus.LODGED, null, null, null));
        when(repository.findWithDossierById(lodged.getId())).thenReturn(Optional.of(lodged));

        assertThatThrownBy(() -> service.delete(lodged.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DECLARATION_NOT_DELETABLE);
        verify(repository, never()).delete(any());
    }

    @Test
    void circuitIsOnlyAssignedToLodgedDeclarations() {
        assertThatThrownBy(() -> service.create(dossier.getId(), new CustomsDeclarationRequest(
                "D-2", null, "Dakar", null, null, CustomsCircuit.GREEN, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("après le dépôt");

        CustomsDeclarationResponse lodged = service.create(dossier.getId(), new CustomsDeclarationRequest(
                "D-3", null, "Dakar", null, CustomsStatus.LODGED, CustomsCircuit.RED, null, null));
        assertThat(lodged.customsCircuit()).isEqualTo(CustomsCircuit.RED);
    }
}
