package com.escale.transit.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.AirWaybill;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AirWaybillRepository extends JpaRepository<AirWaybill, UUID> {

    /** LTA d'un dossier : volume borné, sans pagination. */
    List<AirWaybill> findByDossierIdOrderByCreatedAtAsc(UUID dossierId);

    @EntityGraph(attributePaths = "dossier")
    Optional<AirWaybill> findWithDossierById(UUID id);

    @EntityGraph(attributePaths = "dossier")
    Page<AirWaybill> findByAwbNumberContaining(String fragment, Pageable pageable);

    boolean existsByDossierIdAndAwbNumber(UUID dossierId, String awbNumber);

    boolean existsByDossierIdAndAwbNumberAndIdNot(UUID dossierId, String awbNumber, UUID id);

    long countByDossierId(UUID dossierId);
}
