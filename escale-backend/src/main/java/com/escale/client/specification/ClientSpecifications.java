package com.escale.client.specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.escale.client.entity.Client;
import com.escale.common.util.LikePatterns;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

public final class ClientSpecifications {

    private ClientSpecifications() {
    }

    public static Specification<Client> matching(ClientSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (hasText(criteria.query())) {
                String pattern = LikePatterns.containsIgnoreCase(criteria.query());
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern, LikePatterns.ESCAPE),
                        // Couvert par l'index trigramme ix_client_company_name_trgm.
                        cb.like(cb.lower(root.get("companyName")), pattern, LikePatterns.ESCAPE),
                        cb.like(cb.lower(root.get("ninea")), pattern, LikePatterns.ESCAPE),
                        cb.like(cb.lower(root.get("nif")), pattern, LikePatterns.ESCAPE),
                        cb.like(root.get("email"), pattern, LikePatterns.ESCAPE)));
            }
            if (criteria.clientType() != null) {
                predicates.add(cb.equal(root.get("clientType"), criteria.clientType()));
            }
            if (criteria.status() != null) {
                predicates.add(cb.equal(root.get("status"), criteria.status()));
            }
            if (hasText(criteria.city())) {
                predicates.add(cb.equal(cb.lower(root.get("city")), criteria.city().trim().toLowerCase(Locale.ROOT)));
            }
            if (hasText(criteria.countryCode())) {
                predicates.add(cb.equal(root.get("countryCode"), criteria.countryCode().trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
