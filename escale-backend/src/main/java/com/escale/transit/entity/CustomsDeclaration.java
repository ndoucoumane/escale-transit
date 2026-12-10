package com.escale.transit.entity;

import java.time.LocalDate;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.CustomsCircuit;
import com.escale.transit.enums.CustomsStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Déclaration en douane rattachée à un dossier (un dossier peut en compter plusieurs). */
@Getter
@Entity
@Table(name = "customs_declaration")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomsDeclaration extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dossier_id", nullable = false, updatable = false)
    private TransitDossier dossier;

    @Column(name = "declaration_number", nullable = false, length = 50)
    private String declarationNumber;

    @Column(name = "declaration_date")
    private LocalDate declarationDate;

    @Column(name = "customs_office", nullable = false, length = 100)
    private String customsOffice;

    @Column(name = "customs_regime", length = 50)
    private String customsRegime;

    @Enumerated(EnumType.STRING)
    @Column(name = "customs_status", nullable = false, length = 20)
    private CustomsStatus customsStatus;

    /** Circuit de dédouanement attribué par la douane après le dépôt ; toujours nul sur un brouillon. */
    @Enumerated(EnumType.STRING)
    @Column(name = "customs_circuit", length = 10)
    private CustomsCircuit customsCircuit;

    @Column(name = "customs_reference", length = 100)
    private String customsReference;

    @Column(name = "notes", length = 2000)
    private String notes;

    public static CustomsDeclaration create(TransitDossier dossier, DeclarationDetails details) {
        CustomsDeclaration declaration = new CustomsDeclaration();
        declaration.dossier = dossier;
        declaration.apply(details);
        return declaration;
    }

    public void update(DeclarationDetails details) {
        apply(details);
    }

    public boolean isDeletable() {
        return customsStatus == CustomsStatus.DRAFT;
    }

    private void apply(DeclarationDetails details) {
        this.declarationNumber = details.declarationNumber();
        this.declarationDate = details.declarationDate();
        this.customsOffice = details.customsOffice();
        this.customsRegime = details.customsRegime();
        this.customsStatus = details.customsStatus();
        this.customsCircuit = details.customsCircuit();
        this.customsReference = details.customsReference();
        this.notes = details.notes();
    }

    public record DeclarationDetails(String declarationNumber, LocalDate declarationDate, String customsOffice,
                                     String customsRegime, CustomsStatus customsStatus, CustomsCircuit customsCircuit,
                                     String customsReference, String notes) {
    }
}
