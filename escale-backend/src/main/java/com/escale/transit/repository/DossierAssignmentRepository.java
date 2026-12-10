package com.escale.transit.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.enums.AssignmentRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DossierAssignmentRepository extends JpaRepository<DossierAssignment, UUID> {

    @EntityGraph(attributePaths = {"user", "assignedBy", "unassignedBy"})
    List<DossierAssignment> findByDossierIdAndUnassignedAtIsNullOrderByAssignedAtAsc(UUID dossierId);

    /** Historique complet : quelques dizaines d'entrées par dossier au plus. */
    @EntityGraph(attributePaths = {"user", "assignedBy", "unassignedBy"})
    List<DossierAssignment> findByDossierIdOrderByAssignedAtDescIdAsc(UUID dossierId);

    Optional<DossierAssignment> findByDossierIdAndUserIdAndUnassignedAtIsNull(UUID dossierId, UUID userId);

    Optional<DossierAssignment> findByDossierIdAndRoleInDossierAndUnassignedAtIsNull(UUID dossierId, AssignmentRole role);

    @EntityGraph(attributePaths = {"user", "dossier"})
    Optional<DossierAssignment> findByIdAndDossierId(UUID id, UUID dossierId);
}
