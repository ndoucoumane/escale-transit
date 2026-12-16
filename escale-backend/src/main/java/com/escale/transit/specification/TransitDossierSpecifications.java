package com.escale.transit.specification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.escale.common.util.LikePatterns;
import com.escale.transit.entity.AirWaybill;
import com.escale.transit.entity.BillOfLading;
import com.escale.transit.entity.CustomsDeclaration;
import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.entity.TransitDossier;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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
            if (hasText(criteria.dossierNumber())) {
                // Numéros stockés en majuscules : comparaison directe, couverte par l'index trigramme.
                predicates.add(cb.like(root.get("dossierNumber"), upperContains(criteria.dossierNumber()),
                        LikePatterns.ESCAPE));
            }
            if (hasText(criteria.declarationNumber())) {
                predicates.add(cb.exists(childWithNumber(query, cb, root, CustomsDeclaration.class, "dossier",
                        "declarationNumber", criteria.declarationNumber())));
            }
            if (hasText(criteria.blNumber())) {
                predicates.add(cb.exists(childWithNumber(query, cb, root, BillOfLading.class, "dossier",
                        "blNumber", criteria.blNumber())));
            }
            if (hasText(criteria.awbNumber())) {
                predicates.add(cb.exists(childWithNumber(query, cb, root, AirWaybill.class, "dossier",
                        "awbNumber", criteria.awbNumber())));
            }
            if (hasText(criteria.containerNumber())) {
                Subquery<Integer> container = query.subquery(Integer.class);
                Root<DossierContainer> association = container.from(DossierContainer.class);
                container.select(cb.literal(1)).where(
                        cb.equal(association.get("dossier"), root),
                        cb.like(association.get("container").get("containerNumber"),
                                upperContains(criteria.containerNumber()), LikePatterns.ESCAPE));
                predicates.add(cb.exists(container));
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
            if (criteria.assignedUserId() != null) {
                Subquery<Integer> assigned = query.subquery(Integer.class);
                Root<DossierAssignment> assignment = assigned.from(DossierAssignment.class);
                assigned.select(cb.literal(1)).where(
                        cb.equal(assignment.get("dossier"), root),
                        cb.equal(assignment.get("user").get("id"), criteria.assignedUserId()),
                        cb.isNull(assignment.get("unassignedAt")));
                predicates.add(cb.exists(assigned));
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

    /** EXISTS sur un élément rattaché au dossier dont le numéro (normalisé en majuscules) contient le fragment. */
    private static <T> Subquery<Integer> childWithNumber(CriteriaQuery<?> query, CriteriaBuilder cb,
                                                         Root<TransitDossier> dossier, Class<T> childType,
                                                         String dossierAttribute, String numberAttribute,
                                                         String fragment) {
        Subquery<Integer> subquery = query.subquery(Integer.class);
        Root<T> child = subquery.from(childType);
        subquery.select(cb.literal(1)).where(
                cb.equal(child.get(dossierAttribute), dossier),
                cb.like(child.get(numberAttribute), upperContains(fragment), LikePatterns.ESCAPE));
        return subquery;
    }

    /** Les numéros sont stockés sans espace ni séparateur superflu, en majuscules. */
    private static String upperContains(String fragment) {
        return LikePatterns.containsIgnoreCase(fragment.replaceAll("\\s+", "")).toUpperCase(Locale.ROOT);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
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
