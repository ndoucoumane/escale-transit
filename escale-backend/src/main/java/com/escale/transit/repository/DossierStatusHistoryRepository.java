package com.escale.transit.repository;

import java.util.List;
import java.util.UUID;

import com.escale.transit.entity.DossierStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DossierStatusHistoryRepository extends JpaRepository<DossierStatusHistory, UUID> {

    /** Historique d'un dossier : quelques dizaines d'entrées au plus, renvoyées sans pagination. */
    @EntityGraph(attributePaths = "changedBy")
    List<DossierStatusHistory> findByDossierIdOrderByEntryOrderAsc(UUID dossierId);
}
