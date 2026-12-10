package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import com.escale.common.exception.ValidationException;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.transit.dto.request.AssignUserRequest;
import com.escale.transit.dto.response.DossierAssignmentResponse;
import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.AssignmentRole;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.repository.DossierAssignmentRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.service.DossierAssignmentService;
import com.escale.transit.service.TransitDossierFinder;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DossierAssignmentServiceTest {

    private final DossierAssignmentRepository repository = mock(DossierAssignmentRepository.class);
    private final TransitDossierRepository dossierRepository = mock(TransitDossierRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final DossierAssignmentService service = new DossierAssignmentService(repository,
            new TransitDossierFinder(dossierRepository), userRepository, new MutableClock(TestEntities.NOW));

    private final TransitDossier dossier = TransitTestFixtures.dossier(DossierStatus.IN_PROGRESS);
    private final User manager = TestEntities.user("manager@escale.test");
    private final User awa = TestEntities.user("awa@escale.test");
    private final User moussa = TestEntities.user("moussa@escale.test");
    private AuthenticatedUser actor;

    @BeforeEach
    void setUp() {
        actor = TestEntities.principal(manager, Permissions.TRANSIT_DOSSIER_ASSIGN);
        when(dossierRepository.findWithRelationsById(dossier.getId())).thenReturn(Optional.of(dossier));
        when(userRepository.getReferenceById(manager.getId())).thenReturn(manager);
        when(repository.save(any(DossierAssignment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        for (User agent : new User[] {awa, moussa}) {
            when(userRepository.findById(agent.getId())).thenReturn(Optional.of(agent));
            when(userRepository.findPermissionCodes(agent.getId())).thenReturn(Set.of(Permissions.TRANSIT_DOSSIER_UPDATE));
        }
    }

    @Test
    void newLeadReplacesCurrentLeadAndIsReflectedOnDossier() {
        DossierAssignment currentLead = DossierAssignment.start(dossier, awa, AssignmentRole.LEAD, manager, TestEntities.NOW);
        dossier.setLeadAgent(awa);
        when(repository.findByDossierIdAndRoleInDossierAndUnassignedAtIsNull(dossier.getId(), AssignmentRole.LEAD))
                .thenReturn(Optional.of(currentLead));

        DossierAssignmentResponse response = service.assign(actor, dossier.getId(),
                new AssignUserRequest(moussa.getId(), AssignmentRole.LEAD));

        assertThat(response.user().email()).isEqualTo("moussa@escale.test");
        assertThat(currentLead.isActive()).as("l'ancien responsable est clôturé, pas supprimé").isFalse();
        assertThat(currentLead.getUnassignedBy()).isEqualTo(manager);
        assertThat(dossier.getAssignedUser()).isEqualTo(moussa);
    }

    @Test
    void sameRoleIsIdempotentAndRoleChangeEndsPreviousAssignment() {
        DossierAssignment support = DossierAssignment.start(dossier, awa, AssignmentRole.SUPPORT, manager, TestEntities.NOW);
        when(repository.findByDossierIdAndUserIdAndUnassignedAtIsNull(dossier.getId(), awa.getId()))
                .thenReturn(Optional.of(support));

        service.assign(actor, dossier.getId(), new AssignUserRequest(awa.getId(), AssignmentRole.SUPPORT));
        verify(repository, never()).save(any());

        service.assign(actor, dossier.getId(), new AssignUserRequest(awa.getId(), AssignmentRole.LEAD));
        assertThat(support.isActive()).isFalse();
        assertThat(dossier.getAssignedUser()).isEqualTo(awa);
    }

    @Test
    void ineligibleAgentsAreRejected() {
        User accountant = TestEntities.user("compta@escale.test");
        when(userRepository.findById(accountant.getId())).thenReturn(Optional.of(accountant));
        when(userRepository.findPermissionCodes(accountant.getId())).thenReturn(Set.of(Permissions.TRANSIT_DOSSIER_READ));

        assertThatThrownBy(() -> service.assign(actor, dossier.getId(),
                new AssignUserRequest(accountant.getId(), AssignmentRole.SUPPORT)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("pas habilité");
    }

    @Test
    void terminalDossierCannotBeAssigned() {
        TransitDossier closed = TransitTestFixtures.dossier(DossierStatus.CANCELLED);
        when(dossierRepository.findWithRelationsById(closed.getId())).thenReturn(Optional.of(closed));

        assertThatThrownBy(() -> service.assign(actor, closed.getId(), new AssignUserRequest(awa.getId(), AssignmentRole.LEAD)))
                .extracting("errorCode").isEqualTo(TransitErrorCode.DOSSIER_NOT_EDITABLE);
    }

    @Test
    void unassigningLeadClearsDossierLeadAndIsIdempotent() {
        DossierAssignment lead = DossierAssignment.start(dossier, awa, AssignmentRole.LEAD, manager, TestEntities.NOW);
        dossier.setLeadAgent(awa);
        when(repository.findByIdAndDossierId(lead.getId(), dossier.getId())).thenReturn(Optional.of(lead));

        assertThat(service.unassign(actor, dossier.getId(), lead.getId()).active()).isFalse();
        assertThat(dossier.getAssignedUser()).isNull();
        assertThat(service.unassign(actor, dossier.getId(), lead.getId()).unassignedAt()).isEqualTo(TestEntities.NOW);
    }
}
