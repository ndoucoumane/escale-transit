package com.escale.transit.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.BillOfLading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillOfLadingRepository extends JpaRepository<BillOfLading, UUID> {

    /** BL d'un dossier : volume borné, sans pagination. */
    List<BillOfLading> findByDossierIdOrderByCreatedAtAsc(UUID dossierId);

    @EntityGraph(attributePaths = "dossier")
    Optional<BillOfLading> findWithDossierById(UUID id);

    @EntityGraph(attributePaths = "dossier")
    Page<BillOfLading> findByBlNumberContaining(String fragment, Pageable pageable);

    boolean existsByDossierIdAndBlNumber(UUID dossierId, String blNumber);

    boolean existsByDossierIdAndBlNumberAndIdNot(UUID dossierId, String blNumber, UUID id);

    long countByDossierId(UUID dossierId);
}
