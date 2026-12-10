package com.escale.transit.repository;

import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.TransitDossier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransitDossierRepository extends JpaRepository<TransitDossier, UUID>,
        JpaSpecificationExecutor<TransitDossier> {

    /** Client et agent chargés dans la même requête (jointures *-à-un : compatibles avec la pagination). */
    @Override
    @EntityGraph(attributePaths = {"client", "assignedUser"})
    Page<TransitDossier> findAll(Specification<TransitDossier> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"client", "assignedUser"})
    Optional<TransitDossier> findWithRelationsById(UUID id);

    @EntityGraph(attributePaths = {"client", "assignedUser"})
    Optional<TransitDossier> findByDossierNumber(String dossierNumber);

    /**
     * Incrémente atomiquement le compteur de l'année et renvoie le nouveau rang. Le verrou de ligne
     * est conservé jusqu'à la fin de la transaction : deux créations simultanées obtiennent des rangs
     * distincts, et un rang n'est consommé que si la création aboutit.
     */
    @Query(value = """
            insert into dossier_number_counter (year, last_value) values (:year, 1)
            on conflict (year) do update set last_value = dossier_number_counter.last_value + 1
            returning last_value""", nativeQuery = true)
    int nextNumberForYear(@Param("year") int year);
}
