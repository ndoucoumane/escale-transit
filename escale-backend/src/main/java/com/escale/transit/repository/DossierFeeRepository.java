package com.escale.transit.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.DossierFee;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DossierFeeRepository extends JpaRepository<DossierFee, UUID> {

    /** Frais d'un dossier : volume borné, sans pagination. */
    List<DossierFee> findByDossierIdOrderByCreatedAtAsc(UUID dossierId);

    @EntityGraph(attributePaths = "dossier")
    Optional<DossierFee> findWithDossierById(UUID id);

    /** Par devise : nombre, total, montant réglé. Les montants ne s'additionnent jamais entre devises. */
    @Query("""
            select f.currency, count(f), sum(f.amount),
                   coalesce(sum(case when f.paymentStatus = com.escale.transit.enums.FeePaymentStatus.PAID
                                     then f.amount end), 0)
            from DossierFee f where f.dossier.id = :dossierId
            group by f.currency order by f.currency""")
    List<Object[]> loadTotalsByCurrency(@Param("dossierId") UUID dossierId);
}
