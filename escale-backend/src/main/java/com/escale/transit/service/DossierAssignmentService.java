package com.escale.transit.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.ForbiddenException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.transit.dto.request.AssignUserRequest;
import com.escale.transit.dto.response.DossierAssignmentResponse;
import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.AssignmentRole;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.DossierAssignmentRepository;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Affectation des agents aux dossiers, seule source de vérité sur le responsable principal (LEAD) :
 * {@code TransitDossier#assignedUser} n'en est que le reflet, maintenu ici.
 *
 * <p>Règles : un agent affecté doit être actif et habilité (TRANSIT_DOSSIER_UPDATE) ; au plus une
 * affectation active par agent et un seul LEAD actif par dossier (garantis aussi par des index
 * uniques) ; retirer une affectation la clôture sans la supprimer.
 */
@Service
@Transactional(readOnly = true)
public class DossierAssignmentService {

    private static final Logger log = LoggerFactory.getLogger(DossierAssignmentService.class);

    private final DossierAssignmentRepository repository;
    private final TransitDossierFinder dossiers;
    private final UserRepository userRepository;
    private final Clock clock;

    public DossierAssignmentService(DossierAssignmentRepository repository, TransitDossierFinder dossiers,
                                    UserRepository userRepository, Clock clock) {
        this.repository = repository;
        this.dossiers = dossiers;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    /** Agents actifs ; avec {@code includeHistory}, toutes les affectations (les plus récentes d'abord). */
    public List<DossierAssignmentResponse> list(UUID dossierId, boolean includeHistory) {
        TransitDossier dossier = dossiers.require(dossierId);
        List<DossierAssignment> assignments = includeHistory
                ? repository.findByDossierIdOrderByAssignedAtDescIdAsc(dossierId)
                : repository.findByDossierIdAndUnassignedAtIsNullOrderByAssignedAtAsc(dossierId);
        return assignments.stream().map(assignment -> TransitDocumentMapper.toResponse(assignment, dossier)).toList();
    }

    /**
     * Affecte (ou réaffecte) un agent. Idempotent si l'agent est déjà affecté avec ce rôle ; un changement
     * de rôle clôture l'affectation précédente. Un nouveau LEAD remplace le LEAD actuel.
     */
    @Transactional
    public DossierAssignmentResponse assign(AuthenticatedUser actor, UUID dossierId, AssignUserRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        User user = requireEligible(request.userId(), "userId");
        return TransitDocumentMapper.toResponse(assignInternal(actor, dossier, user, request.role()), dossier);
    }

    /** Clôture l'affectation (idempotent). Retirer le LEAD laisse le dossier sans responsable principal. */
    @Transactional
    public DossierAssignmentResponse unassign(AuthenticatedUser actor, UUID dossierId, UUID assignmentId) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DossierAssignment assignment = repository.findByIdAndDossierId(assignmentId, dossierId)
                .orElseThrow(() -> ResourceNotFoundException.of("Affectation", assignmentId));
        if (assignment.isActive()) {
            end(assignment, actor, clock.instant());
            repository.flush();
            if (assignment.getRoleInDossier() == AssignmentRole.LEAD) {
                dossier.setLeadAgent(null);
            }
            log.info("Agent {} retiré du dossier {}", assignment.getUser().getId(), dossier.getDossierNumber());
        }
        return TransitDocumentMapper.toResponse(assignment, dossier);
    }

    /**
     * Changement du responsable principal depuis le formulaire du dossier (création ou modification).
     * Exige TRANSIT_DOSSIER_ASSIGN, sauf pour un agent qui se désigne lui-même à la création.
     * À appeler avant toute autre modification du dossier dans la transaction (les écritures
     * d'affectation provoquent des flush intermédiaires).
     */
    @Transactional
    public void changeLead(AuthenticatedUser actor, TransitDossier dossier, UUID newLeadId, boolean creation) {
        UUID currentLeadId = dossier.getAssignedUser() == null ? null : dossier.getAssignedUser().getId();
        if (Objects.equals(currentLeadId, newLeadId)) {
            return;
        }
        boolean selfAssignmentAtCreation = creation && actor.userId().equals(newLeadId);
        if (!selfAssignmentAtCreation && !actor.hasPermission(Permissions.TRANSIT_DOSSIER_ASSIGN)) {
            throw new ForbiddenException(CommonErrorCode.INSUFFICIENT_PRIVILEGES,
                    "Désigner un autre responsable principal exige la permission TRANSIT_DOSSIER_ASSIGN.");
        }
        if (newLeadId == null) {
            repository.findByDossierIdAndRoleInDossierAndUnassignedAtIsNull(dossier.getId(), AssignmentRole.LEAD)
                    .ifPresent(lead -> end(lead, actor, clock.instant()));
            repository.flush();
            dossier.setLeadAgent(null);
            return;
        }
        assignInternal(actor, dossier, requireEligible(newLeadId, "assignedUserId"), AssignmentRole.LEAD);
    }

    /** Un agent affectable est actif et habilité à traiter les dossiers. */
    User requireEligible(UUID userId, String field) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ValidationException.ofField(field, "Utilisateur inconnu : " + userId));
        if (!user.isEnabled()) {
            throw ValidationException.ofField(field, "L'utilisateur %s est désactivé.".formatted(user.getEmail()));
        }
        if (!userRepository.findPermissionCodes(userId).contains(Permissions.TRANSIT_DOSSIER_UPDATE)) {
            throw ValidationException.ofField(field,
                    "L'utilisateur %s n'est pas habilité à traiter des dossiers.".formatted(user.getEmail()));
        }
        return user;
    }

    private DossierAssignment assignInternal(AuthenticatedUser actor, TransitDossier dossier, User user,
                                             AssignmentRole role) {
        Instant now = clock.instant();
        Optional<DossierAssignment> current =
                repository.findByDossierIdAndUserIdAndUnassignedAtIsNull(dossier.getId(), user.getId());
        if (current.isPresent() && current.get().getRoleInDossier() == role) {
            return current.get();
        }
        boolean wasLead = current.map(a -> a.getRoleInDossier() == AssignmentRole.LEAD).orElse(false);
        current.ifPresent(assignment -> end(assignment, actor, now));
        if (role == AssignmentRole.LEAD) {
            repository.findByDossierIdAndRoleInDossierAndUnassignedAtIsNull(dossier.getId(), AssignmentRole.LEAD)
                    .ifPresent(lead -> end(lead, actor, now));
        }
        // Les index uniques partiels sont vérifiés à chaque instruction : clôturer avant d'insérer.
        repository.flush();

        DossierAssignment assignment = repository.save(
                DossierAssignment.start(dossier, user, role, userRepository.getReferenceById(actor.userId()), now));
        repository.flush();
        // Reflet sur le dossier appliqué en dernier : un seul incrément de version par opération.
        if (role == AssignmentRole.LEAD) {
            dossier.setLeadAgent(user);
        } else if (wasLead) {
            dossier.setLeadAgent(null);
        }
        log.info("Agent {} affecté au dossier {} ({})", user.getId(), dossier.getDossierNumber(), role);
        return assignment;
    }

    private void end(DossierAssignment assignment, AuthenticatedUser actor, Instant now) {
        assignment.end(userRepository.getReferenceById(actor.userId()), now);
    }
}
