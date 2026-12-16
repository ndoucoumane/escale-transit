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
import java.time.Instant;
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
import com.escale.transit.enums.FreeTimeKind;
import com.escale.transit.enums.FreeTimeStatus;
import com.escale.transit.dto.response.FreeTimeAlertResponse;
import com.escale.transit.dto.request.UpdateDossierContainerRequest;
import org.springframework.test.util.ReflectionTestUtils;
import com.escale.transit.repository.BillOfLadingRepository;
import com.escale.transit.repository.ContainerRepository;
import com.escale.transit.repository.CustomsDeclarationRepository;
import com.escale.transit.repository.DossierContainerRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.BillOfLadingService;
import com.escale.transit.service.ContainerService;
import com.escale.transit.service.CustomsDeclarationService;
import com.escale.transit.service.FreeTimeCalculator;
import com.escale.transit.service.TransitDossierFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Conteneurs : enregistrement, réutilisation sans modification silencieuse, conteneur déjà utilisé, poids,
 * dates de franchise et alertes.
 */
class ContainerServiceTest {

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);

    @BeforeEach
    void dossiers() {
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));
    }


    private final ContainerRepository containerRepository = mock(ContainerRepository.class);
    private final DossierContainerRepository associationRepository = mock(DossierContainerRepository.class);
    private final CustomsDeclarationRepository declarationRepository = mock(CustomsDeclarationRepository.class);
    /** 12 mars 2026 à Dakar (UTC+0). */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-03-12T10:00:00Z"));
    private final FreeTimeCalculator freeTime = new FreeTimeCalculator(clock, ZoneId.of("Africa/Dakar"), 3);
    private final ContainerService service = new ContainerService(containerRepository, associationRepository,
            declarationRepository, finder, freeTime, true);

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

    @Test
    void freeTimeDatesFollowTheContainerJourneyAndAreNeverInTheFuture() {
        when(containerRepository.lockByContainerNumber("CSQU3054383")).thenReturn(Optional.empty());
        LocalDate march1 = LocalDate.of(2026, 3, 1);

        assertThatThrownBy(() -> service.attach(dossier.getId(), journey("CSQU3054383", march1.plusDays(20), null, null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("futur");
        assertThatThrownBy(() -> service.attach(dossier.getId(), journey("CSQU3054383", null, march1, null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("débarquement");
        assertThatThrownBy(() -> service.attach(dossier.getId(), journey("CSQU3054383", march1, march1.minusDays(1), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("précéder");
        assertThatThrownBy(() -> service.attach(dossier.getId(), journey("CSQU3054383", march1, null, march1)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("sortie du port");
        verify(associationRepository, never()).saveAndFlush(any());

        DossierContainerResponse attached = service.attach(dossier.getId(),
                journey("CSQU3054383", march1, march1.plusDays(9), null));
        assertThat(attached.demurrage().status()).isEqualTo(FreeTimeStatus.ENDED_IN_TIME);
        assertThat(attached.detention().status()).isEqualTo(FreeTimeStatus.RUNNING);
    }

    @Test
    void updateRecordsPortExitAndComputesDemurrage() {
        Container known = Container.register("CSQU3054383", ContainerType.DRY, (short) 20, null, null);
        DossierContainer association = DossierContainer.attach(dossier, known,
                new DossierContainer.LoadDetails(null, null, null, null),
                new DossierContainer.FreeTimeDetails(LocalDate.of(2026, 3, 1), 10, new BigDecimal("25000"),
                        null, null, null, null));
        ReflectionTestUtils.setField(association, "version", 0L);
        when(associationRepository.findByIdAndDossierId(association.getId(), dossier.getId()))
                .thenReturn(Optional.of(association));

        DossierContainerResponse updated = service.updateAssociation(dossier.getId(), association.getId(),
                new UpdateDossierContainerRequest(null, null, null, null, LocalDate.of(2026, 3, 1), 10,
                        new BigDecimal("25000"), LocalDate.of(2026, 3, 12), 15, null, null, 0L));

        // Exemple de référence moins 3 jours : sortie le 12 mars, 2 jours facturés.
        assertThat(updated.demurrage().status()).isEqualTo(FreeTimeStatus.ENDED_LATE);
        assertThat(updated.demurrage().daysExceeded()).isEqualTo(2);
        assertThat(updated.demurrage().penaltyAmount()).isEqualByComparingTo("50000");
        assertThat(updated.detention().daysRemaining()).isEqualTo(14);
    }

    @Test
    void alertsListExceededFirstThenClosestDeadlinesWithRedCircuit() {
        TransitDossier blocked = TransitTestFixtures.dossier(DossierStatus.BLOCKED);
        DossierContainer late = running(dossier, "MSKU9070323", LocalDate.of(2026, 3, 1), 5, null);
        DossierContainer soon = running(blocked, "CSQU3054383", LocalDate.of(2026, 3, 5), 10, null);
        DossierContainer quiet = running(dossier, "TGHU1234560", LocalDate.of(2026, 3, 10), 10, null);
        when(associationRepository.findWithRunningFreeTime(any())).thenReturn(List.of(soon, quiet, late));
        when(declarationRepository.findDossiersInPendingRedCircuit(any())).thenReturn(List.of(blocked.getId()));

        List<FreeTimeAlertResponse> alerts = service.freeTimeAlerts();

        assertThat(alerts).extracting(FreeTimeAlertResponse::containerNumber).containsExactly("MSKU9070323", "CSQU3054383");
        assertThat(alerts.get(0).status()).isEqualTo(FreeTimeStatus.EXCEEDED);
        assertThat(alerts.get(0).daysExceeded()).isEqualTo(7);
        assertThat(alerts.get(0).kind()).isEqualTo(FreeTimeKind.DEMURRAGE);
        assertThat(alerts.get(0).redCircuit()).isFalse();
        assertThat(alerts.get(1).status()).isEqualTo(FreeTimeStatus.EXPIRING);
        assertThat(alerts.get(1).daysRemaining()).isEqualTo(2);
        assertThat(alerts.get(1).redCircuit()).isTrue();
    }

    private static DossierContainer running(TransitDossier owner, String number, LocalDate discharge, int freeDays,
                                            BigDecimal rate) {
        return DossierContainer.attach(owner, Container.register(number, ContainerType.DRY, (short) 40, null, null),
                new DossierContainer.LoadDetails(null, null, null, null),
                new DossierContainer.FreeTimeDetails(discharge, freeDays, rate, null, null, null, null));
    }

    private AttachContainerRequest request(String number, ContainerType type, Integer size, BigDecimal grossWeight) {
        return new AttachContainerRequest(number, type, size, null, null, "sl-001", "Riz", grossWeight, 400,
                null, null, null, null, null, null, null);
    }

    private AttachContainerRequest journey(String number, LocalDate discharge, LocalDate portExit, LocalDate emptyReturn) {
        return new AttachContainerRequest(number, ContainerType.DRY, 20, null, null, null, null, null, null,
                discharge, 10, null, portExit, 15, null, emptyReturn);
    }
}
