package com.escale.transit.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.DossierContainer;
import com.escale.transit.enums.DossierStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DossierContainerRepository extends JpaRepository<DossierContainer, UUID> {

    @EntityGraph(attributePaths = "container")
    List<DossierContainer> findByDossierIdOrderByCreatedAtAsc(UUID dossierId);

    @EntityGraph(attributePaths = {"container", "dossier"})
    Optional<DossierContainer> findByIdAndDossierId(UUID id, UUID dossierId);

    boolean existsByDossierIdAndContainerId(UUID dossierId, UUID containerId);

    /** Rattachements les plus récents d'un conteneur (historique d'utilisation). */
    @EntityGraph(attributePaths = "dossier")
    List<DossierContainer> findByContainerIdOrderByCreatedAtDesc(UUID containerId, Pageable pageable);

    /** Dossier en cours (autre que celui indiqué) auquel le conteneur est déjà rattaché. */
    @Query("""
            select dc.dossier.dossierNumber from DossierContainer dc
            where dc.container.id = :containerId and dc.dossier.id <> :dossierId and dc.dossier.status in :statuses""")
    List<String> findOtherDossiersUsing(@Param("containerId") UUID containerId, @Param("dossierId") UUID dossierId,
                                        @Param("statuses") Collection<DossierStatus> statuses);

    /** Rattachements dont une franchise court encore (surestaries ou détention), dossiers non archivés. */
    @EntityGraph(attributePaths = {"container", "dossier"})
    @Query("""
            select dc from DossierContainer dc
            where dc.dossier.status in :statuses and dc.dossier.archivedAt is null
              and ((dc.dischargeDate is not null and dc.demurrageFreeDays is not null and dc.portExitDate is null)
                or (dc.portExitDate is not null and dc.detentionFreeDays is not null and dc.emptyReturnDate is null))""")
    List<DossierContainer> findWithRunningFreeTime(@Param("statuses") Collection<DossierStatus> statuses);

    @Query("""
            select count(dc), coalesce(sum(dc.grossWeightKg), 0), coalesce(sum(dc.packageCount), 0)
            from DossierContainer dc where dc.dossier.id = :dossierId""")
    List<Object[]> loadTotals(@Param("dossierId") UUID dossierId);
}
