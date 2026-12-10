package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.escale.client.entity.Client;
import com.escale.client.enums.ClientType;
import com.escale.client.repository.ClientRepository;
import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.ConcurrentModificationException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.transit.dto.request.ChangeDossierStatusRequest;
import com.escale.transit.dto.request.CreateTransitDossierRequest;
import com.escale.transit.dto.request.UpdateTransitDossierRequest;
import com.escale.transit.dto.response.TransitDossierResponse;
import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.entity.DossierStatusHistory;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import com.escale.transit.repository.DossierAssignmentRepository;
import com.escale.transit.repository.DossierStatusHistoryRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.DossierAssignmentService;
import com.escale.transit.service.DossierNumberGenerator;
import com.escale.transit.service.TransitDossierFinder;
import com.escale.transit.service.TransitDossierService;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class TransitDossierServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final DossierStatusHistoryRepository historyRepository = mock(DossierStatusHistoryRepository.class);
    private final ClientRepository clientRepository = mock(ClientRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final DossierNumberGenerator numberGenerator = mock(DossierNumberGenerator.class);
    private final MutableClock clock = new MutableClock(TestEntities.NOW);
    private final TransitDossierFinder finder = new TransitDossierFinder(dossierRepository);
    private final DossierAssignmentRepository assignmentRepository = mock(DossierAssignmentRepository.class);
    private final DossierAssignmentService assignmentService =
            new DossierAssignmentService(assignmentRepository, finder, userRepository, clock);
    private final TransitDossierService service = new TransitDossierService(dossierRepository, historyRepository,
            clientRepository, userRepository, assignmentService, finder, numberGenerator, clock,
            ZoneId.of("Africa/Dakar"));

    private final Client client = Client.create("CLI-00001", new Client.ClientDetails("Dakar Import", ClientType.COMPANY,
            null, null, null, null, null, null, "SN", null));
    private final User agentUser = TestEntities.user("agent@escale.test");
    private AuthenticatedUser agent;
    private AuthenticatedUser manager;

    @BeforeEach
    void setUp() {
        agent = TestEntities.principal(agentUser, Permissions.TRANSIT_DOSSIER_UPDATE);
        manager = TestEntities.principal(TestEntities.user("manager@escale.test"),
                Permissions.TRANSIT_DOSSIER_UPDATE, Permissions.TRANSIT_DOSSIER_CLOSE, Permissions.TRANSIT_DOSSIER_ASSIGN);
        when(clientRepository.findById(client.getId())).thenReturn(Optional.of(client));
        when(dossierRepository.save(any(TransitDossier.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(numberGenerator.next()).thenReturn("ESC-2026-00007");
    }

    // ---------------------------------------------------------------- création

    @Test
    void createStartsAsDraftWithServerNumberAndHistory() {
        TransitDossierResponse dossier = service.create(agent, create(null, null, null));

        assertThat(dossier.dossierNumber()).isEqualTo("ESC-2026-00007");
        assertThat(dossier.status()).isEqualTo(DossierStatus.DRAFT);
        assertThat(dossier.priority()).isEqualTo(DossierPriority.NORMAL);
        assertThat(dossier.allowedTransitions()).containsExactlyInAnyOrder(DossierStatus.OPEN, DossierStatus.CANCELLED);
        assertThat(dossier.originCountry()).isEqualTo("CN");
        ArgumentCaptor<DossierStatusHistory> history = ArgumentCaptor.forClass(DossierStatusHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getOldStatus()).isNull();
        assertThat(history.getValue().getNewStatus()).isEqualTo(DossierStatus.DRAFT);
    }

    @Test
    void createRefusesInactiveOrUnknownClient() {
        client.deactivate();
        assertThatThrownBy(() -> service.create(agent, create(null, null, null)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.CLIENT_INACTIVE);

        UUID unknown = UUID.randomUUID();
        when(clientRepository.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(agent, new CreateTransitDossierRequest(unknown, DossierType.IMPORT,
                TransportMode.MARITIME, null, "Objet", null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        verify(numberGenerator, never()).next();
    }

    @Test
    void createRejectsIncoherentDates() {
        assertThatThrownBy(() -> service.create(agent, create(TODAY, TODAY.minusDays(1), null)))
                .isInstanceOf(ValidationException.class)
                .satisfies(ex -> assertThat(((ValidationException) ex).getViolations())
                        .extracting("field").containsExactly("arrivalDate"));
    }

    @Test
    void assigneeMustBeEnabledAndAllowedToProcessDossiers() {
        User accountant = TestEntities.user("compta@escale.test");
        when(userRepository.findById(accountant.getId())).thenReturn(Optional.of(accountant));
        when(userRepository.findPermissionCodes(accountant.getId())).thenReturn(Set.of(Permissions.TRANSIT_DOSSIER_READ));
        assertThatThrownBy(() -> service.create(manager, create(null, null, accountant.getId())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("pas habilité");

        accountant.disable();
        assertThatThrownBy(() -> service.create(manager, create(null, null, accountant.getId())))
                .hasMessageContaining("désactivé");
    }

    @Test
    void designatingAnotherLeadRequiresAssignPermissionButSelfAssignmentDoesNot() {
        User colleague = TestEntities.user("collegue@escale.test");
        assertThatThrownBy(() -> service.create(agent, create(null, null, colleague.getId())))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);

        when(userRepository.findById(agentUser.getId())).thenReturn(Optional.of(agentUser));
        when(userRepository.findPermissionCodes(agentUser.getId())).thenReturn(Set.of(Permissions.TRANSIT_DOSSIER_UPDATE));
        when(userRepository.getReferenceById(any())).thenReturn(agentUser);
        TransitDossierResponse dossier = service.create(agent, create(null, null, agentUser.getId()));
        assertThat(dossier.assignedUser().email()).isEqualTo("agent@escale.test");
        verify(assignmentRepository).save(any(DossierAssignment.class));
    }

    // ---------------------------------------------------------------- modification

    @Test
    void updateRequiresCurrentVersionAndEditableDossier() {
        TransitDossier dossier = existing(DossierStatus.OPEN);
        assertThatThrownBy(() -> service.update(agent, dossier.getId(), update(0L)))
                .isInstanceOf(ConcurrentModificationException.class);

        TransitDossier closed = existing(DossierStatus.CLOSED);
        ReflectionTestUtils.setField(closed, "closedAt", TestEntities.NOW);
        assertThatThrownBy(() -> service.update(agent, closed.getId(), update(5L)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    @Test
    void actualDeliveryCannotBeInTheFuture() {
        TransitDossier dossier = existing(DossierStatus.IN_PROGRESS);
        UpdateTransitDossierRequest request = new UpdateTransitDossierRequest(client.getId(), DossierType.IMPORT,
                TransportMode.MARITIME, null, "Objet", null, null, null, null, null, null, null, null, null,
                TODAY.plusDays(1), DossierPriority.HIGH, null, null, 5L);

        assertThatThrownBy(() -> service.update(agent, dossier.getId(), request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("incohérentes");
    }

    // ---------------------------------------------------------------- statut

    @Test
    void validTransitionUpdatesStatusAndRecordsHistory() {
        TransitDossier dossier = existing(DossierStatus.IN_PROGRESS);

        TransitDossierResponse response = service.changeStatus(agent, dossier.getId(),
                new ChangeDossierStatusRequest(DossierStatus.BLOCKED, "  Documents manquants ", 5L));

        assertThat(response.status()).isEqualTo(DossierStatus.BLOCKED);
        ArgumentCaptor<DossierStatusHistory> history = ArgumentCaptor.forClass(DossierStatusHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getOldStatus()).isEqualTo(DossierStatus.IN_PROGRESS);
        assertThat(history.getValue().getReason()).isEqualTo("Documents manquants");
    }

    @Test
    void arbitraryTransitionIsRefused() {
        TransitDossier dossier = existing(DossierStatus.DRAFT);

        assertThatThrownBy(() -> service.changeStatus(manager, dossier.getId(),
                new ChangeDossierStatusRequest(DossierStatus.COMPLETED, null, 5L)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.INVALID_STATUS_TRANSITION);
        assertThatThrownBy(() -> service.changeStatus(manager, dossier.getId(),
                new ChangeDossierStatusRequest(DossierStatus.DRAFT, null, 5L)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.INVALID_STATUS_TRANSITION);
        verify(historyRepository, never()).save(any());
    }

    @Test
    void sensitiveTransitionsNeedReasonAndClosePermission() {
        TransitDossier dossier = existing(DossierStatus.IN_PROGRESS);
        assertThatThrownBy(() -> service.changeStatus(manager, dossier.getId(),
                new ChangeDossierStatusRequest(DossierStatus.BLOCKED, " ", 5L)))
                .isInstanceOf(ValidationException.class);

        TransitDossier completed = existing(DossierStatus.COMPLETED);
        assertThatThrownBy(() -> service.changeStatus(agent, completed.getId(),
                new ChangeDossierStatusRequest(DossierStatus.CLOSED, null, 5L)))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);

        TransitDossierResponse closed = service.changeStatus(manager, completed.getId(),
                new ChangeDossierStatusRequest(DossierStatus.CLOSED, null, 5L));
        assertThat(closed.closedAt()).isEqualTo(TestEntities.NOW);
        assertThat(closed.editable()).isFalse();
        assertThat(closed.allowedTransitions()).isEmpty();
    }

    @Test
    void onlyTerminalDossiersCanBeArchived() {
        TransitDossier open = existing(DossierStatus.OPEN);
        assertThatThrownBy(() -> service.archive(open.getId()))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_ARCHIVABLE);

        TransitDossier cancelled = existing(DossierStatus.CANCELLED);
        assertThat(service.archive(cancelled.getId()).archived()).isTrue();
        assertThat(service.archive(cancelled.getId()).archivedAt()).as("idempotent").isEqualTo(TestEntities.NOW);
    }

    @Test
    void unknownDossierIsNotFound() {
        when(dossierRepository.findWithRelationsById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- outils

    private CreateTransitDossierRequest create(LocalDate departure, LocalDate arrival, UUID assignee) {
        return new CreateTransitDossierRequest(client.getId(), DossierType.IMPORT, TransportMode.MARITIME, null,
                "  Importation   de riz ", "Riz brisé", "cn", "SN", "Shanghai", "Dakar", "MSC Aurora",
                departure, arrival, null, null, assignee, null);
    }

    private UpdateTransitDossierRequest update(Long version) {
        return new UpdateTransitDossierRequest(client.getId(), DossierType.IMPORT, TransportMode.MARITIME, null,
                "Objet modifié", null, null, null, null, null, null, null, null, null, null, DossierPriority.HIGH,
                null, null, version);
    }

    private TransitDossier existing(DossierStatus status) {
        TransitDossier dossier = TransitDossier.create("ESC-2026-00001", client, new TransitDossier.DossierDetails(
                DossierType.IMPORT, TransportMode.MARITIME, null, "Objet", null, null, null, null, null, null,
                null, null, null, null, null), DossierPriority.NORMAL);
        ReflectionTestUtils.setField(dossier, "status", status);
        ReflectionTestUtils.setField(dossier, "version", 5L);
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        return dossier;
    }
}
