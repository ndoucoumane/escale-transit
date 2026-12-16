package com.escale.transit.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.BadReturn;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BadReturnRepository extends JpaRepository<BadReturn, UUID> {

    List<BadReturn> findByFeeIdOrderByReturnedOnAscCreatedAtAsc(UUID feeId);

    /** Renvois de tous les frais d'un dossier, en une requête pour la liste des frais. */
    List<BadReturn> findByFeeDossierIdOrderByReturnedOnAscCreatedAtAsc(UUID dossierId);

    Optional<BadReturn> findByFeeIdAndResubmittedOnIsNull(UUID feeId);
}
