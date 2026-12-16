package com.escale.transit.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.CustomsDeclaration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomsDeclarationRepository extends JpaRepository<CustomsDeclaration, UUID> {

    /** Déclarations d'un dossier : volume borné, sans pagination. */
    List<CustomsDeclaration> findByDossierIdOrderByCreatedAtAsc(UUID dossierId);

    @EntityGraph(attributePaths = "dossier")
    Optional<CustomsDeclaration> findWithDossierById(UUID id);

    @EntityGraph(attributePaths = "dossier")
    Page<CustomsDeclaration> findByDeclarationNumberContaining(String fragment, Pageable pageable);

    boolean existsByCustomsOfficeAndDeclarationNumber(String customsOffice, String declarationNumber);

    boolean existsByCustomsOfficeAndDeclarationNumberAndIdNot(String customsOffice, String declarationNumber, UUID id);

    @Query("select d.customsStatus, count(d) from CustomsDeclaration d where d.dossier.id = :dossierId group by d.customsStatus")
    List<Object[]> countByStatus(@Param("dossierId") UUID dossierId);

    /** Dossiers ayant une déclaration en circuit rouge sans mainlevée : le dédouanement y est ralenti. */
    @Query("""
            select distinct d.dossier.id from CustomsDeclaration d
            where d.dossier.id in :dossierIds and d.customsCircuit = com.escale.transit.enums.CustomsCircuit.RED
              and d.customsStatus not in (com.escale.transit.enums.CustomsStatus.RELEASED,
                                          com.escale.transit.enums.CustomsStatus.CANCELLED)""")
    List<UUID> findDossiersInPendingRedCircuit(@Param("dossierIds") Collection<UUID> dossierIds);
}
