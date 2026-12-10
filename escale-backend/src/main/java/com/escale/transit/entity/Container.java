package com.escale.transit.entity;

import java.math.BigDecimal;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.ContainerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Conteneur physique, identifié par son numéro ISO 6346. Référentiel partagé entre dossiers :
 * ses rattachements successifs sont des {@link DossierContainer}.
 */
@Getter
@Entity
@Table(name = "container")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Container extends AuditableEntity {

    @Column(name = "container_number", nullable = false, updatable = false, length = 11)
    private String containerNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "container_type", nullable = false, length = 20)
    private ContainerType containerType;

    @Column(name = "size_feet", nullable = false)
    private Short sizeFeet;

    @Column(name = "tare_weight_kg", precision = 10, scale = 2)
    private BigDecimal tareWeightKg;

    @Column(name = "max_weight_kg", precision = 10, scale = 2)
    private BigDecimal maxWeightKg;

    public static Container register(String containerNumber, ContainerType type, short sizeFeet,
                                     BigDecimal tareWeightKg, BigDecimal maxWeightKg) {
        Container container = new Container();
        container.containerNumber = containerNumber;
        container.containerType = type;
        container.sizeFeet = sizeFeet;
        container.tareWeightKg = tareWeightKg;
        container.maxWeightKg = maxWeightKg;
        return container;
    }

    /** Complète les poids inconnus ; ne remplace jamais une valeur déjà enregistrée. */
    public void completeWeights(BigDecimal tare, BigDecimal max) {
        if (tareWeightKg == null) {
            tareWeightKg = tare;
        }
        if (maxWeightKg == null) {
            maxWeightKg = max;
        }
    }
}
