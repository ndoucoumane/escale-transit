package com.escale.user.specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.escale.user.entity.User;
import com.escale.user.entity.UserRole;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

public final class UserSpecifications {

    private UserSpecifications() {
    }

    /**
     * Filtres combinés en ET. Le filtre par rôle utilise une sous-requête EXISTS : pas de jointure
     * multipliant les lignes, donc pagination et comptage exacts.
     */
    public static Specification<User> matching(UserSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (criteria.query() != null && !criteria.query().isBlank()) {
                String pattern = "%" + escapeLike(criteria.query().trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(root.get("email"), pattern, '\\'),
                        cb.like(cb.lower(root.get("firstName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("lastName")), pattern, '\\')));
            }
            if (criteria.enabled() != null) {
                predicates.add(cb.equal(root.get("enabled"), criteria.enabled()));
            }
            if (criteria.roleCode() != null && !criteria.roleCode().isBlank()) {
                Subquery<Integer> hasRole = query.subquery(Integer.class);
                Root<UserRole> userRole = hasRole.from(UserRole.class);
                hasRole.select(cb.literal(1)).where(
                        cb.equal(userRole.get("user"), root),
                        cb.equal(userRole.get("role").get("code"), criteria.roleCode().trim()));
                predicates.add(cb.exists(hasRole));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
