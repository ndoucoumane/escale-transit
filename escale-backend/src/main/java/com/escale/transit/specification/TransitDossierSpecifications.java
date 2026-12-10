package com.escale.transit.specification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.escale.common.util.LikePatterns;
import com.escale.transit.entity.TransitDossier;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/**
 * Recherche multicritère exécutée entièrement en SQL (aucun filtrage en mémoire), sur des colonnes indexées.
 */
public final class TransitDossierSpecifications {

    private TransitDossierSpecifications() {
    }

    public static Specification<TransitDossier> matching(TransitDossierSearchCriteria criteria, ZoneId businessZone) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (criteria.dossierNumber() != null && !criteria.dossierNumber().isBlank()) {
                // Numéros stockés en majuscules : comparaison directe, couverte par l'index trigramme.
                predicates.add(cb.like(root.get("dossierNumber"),
                        LikePatterns.containsIgnoreCase(criteria.dossierNumber()).toUpperCase(Locale.ROOT),
                        LikePatterns.ESCAPE));
            }
            if (criteria.clientId() != null) {
                predicates.add(cb.equal(root.get("client").get("id"), criteria.clientId()));
            }
            if (criteria.dossierType() != null) {
                predicates.add(cb.equal(root.get("dossierType"), criteria.dossierType()));
            }
            if (criteria.transportMode() != null) {
                predicates.add(cb.equal(root.get("transportMode"), criteria.transportMode()));
            }
            if (criteria.statuses() != null && !criteria.statuses().isEmpty()) {
                predicates.add(root.get("status").in(criteria.statuses()));
            }
            if (criteria.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), criteria.priority()));
            }
            if (criteria.assignedUserId() != null) {
                predicates.add(cb.equal(root.get("assignedUser").get("id"), criteria.assignedUserId()));
            }
            if (criteria.createdFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startOf(criteria.createdFrom(), businessZone)));
            }
            if (criteria.createdTo() != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), startOf(criteria.createdTo().plusDays(1), businessZone)));
            }
            addDateRange(predicates, cb, root.get("arrivalDate"), criteria.arrivalFrom(), criteria.arrivalTo());
            addDateRange(predicates, cb,
                    cb.coalesce(root.<LocalDate>get("actualDeliveryDate"), root.<LocalDate>get("estimatedDeliveryDate")),
                    criteria.deliveryFrom(), criteria.deliveryTo());
            if (criteria.archived() != null) {
                predicates.add(criteria.archived() ? cb.isNotNull(root.get("archivedAt")) : cb.isNull(root.get("archivedAt")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addDateRange(List<Predicate> predicates, CriteriaBuilder cb, Expression<LocalDate> date,
                                     LocalDate from, LocalDate to) {
        if (from != null) {
            predicates.add(cb.greaterThanOrEqualTo(date, from));
        }
        if (to != null) {
            predicates.add(cb.lessThanOrEqualTo(date, to));
        }
    }

    private static Instant startOf(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).toInstant();
    }
}
