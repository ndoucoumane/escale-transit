package com.escale.common.pagination;

import java.util.List;
import java.util.Set;

import com.escale.common.exception.FieldViolation;
import com.escale.common.exception.ValidationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Restreint les tris demandés par le client à une liste blanche de propriétés.
 * Empêche les tris sur des colonnes sensibles (ex. empreinte de mot de passe, utilisable
 * comme oracle) ou inexistantes (qui provoqueraient une erreur interne).
 */
public final class SortableFields {

    private SortableFields() {
    }

    public static Pageable restrict(Pageable pageable, Set<String> allowedProperties) {
        List<FieldViolation> violations = pageable.getSort().stream()
                .map(Sort.Order::getProperty)
                .filter(property -> !allowedProperties.contains(property))
                .map(property -> new FieldViolation("sort",
                        "Tri non autorisé sur '%s'. Valeurs possibles : %s".formatted(
                                property, String.join(", ", allowedProperties.stream().sorted().toList()))))
                .toList();
        if (!violations.isEmpty()) {
            throw new ValidationException("Critère de tri invalide.", violations);
        }
        return pageable;
    }
}
