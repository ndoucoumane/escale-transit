package com.escale.transit.entity;

import java.time.Instant;
import java.time.LocalDate;

import com.escale.client.entity.Client;
import com.escale.common.exception.BusinessException;
import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import com.escale.user.entity.User;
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
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Dossier de transit. Son statut n'évolue que via {@link #changeStatus}, appelé par le service
 * après validation de la transition ({@code DossierStatusPolicy}) : jamais par simple modification.
 */
@Getter
@Entity
@Table(name = "transit_dossier")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransitDossier extends AuditableEntity {

    @Column(name = "dossier_number", nullable = false, updatable = false, length = 20)
    private String dossierNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Enumerated(EnumType.STRING)
    @Column(name = "dossier_type", nullable = false, length = 20)
    private DossierType dossierType;

    @Enumerated(EnumType.STRING)
    @Column(name = "transport_mode", nullable = false, length = 20)
    private TransportMode transportMode;

    @Column(name = "operation_type", length = 100)
    private String operationType;

    @Column(name = "subject", nullable = false, length = 200)
    private String subject;

    @Column(name = "goods_description", length = 2000)
    private String goodsDescription;

    @Column(name = "origin_country", length = 2)
    private String originCountry;

    @Column(name = "destination_country", length = 2)
    private String destinationCountry;

    @Column(name = "port_of_loading", length = 100)
    private String portOfLoading;

    @Column(name = "port_of_discharge", length = 100)
    private String portOfDischarge;

    @Column(name = "vessel_name", length = 100)
    private String vesselName;

    @Column(name = "departure_date")
    private LocalDate departureDate;

    @Column(name = "arrival_date")
    private LocalDate arrivalDate;

    @Column(name = "estimated_delivery_date")
    private LocalDate estimatedDeliveryDate;

    @Column(name = "actual_delivery_date")
    private LocalDate actualDeliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DossierStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 10)
    private DossierPriority priority;

    /** Colonne calculée par PostgreSQL (tri métier par priorité). */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "priority_rank", insertable = false, updatable = false)
    private Short priorityRank;

    /** Agent responsable principal : reflet de l'affectation LEAD active (voir DossierAssignmentService). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_user_id")
    private User assignedUser;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "notes", length = 4000)
    private String notes;

    public static TransitDossier create(String dossierNumber, Client client, DossierDetails details,
                                        DossierPriority priority) {
        TransitDossier dossier = new TransitDossier();
        dossier.dossierNumber = dossierNumber;
        dossier.status = DossierStatus.DRAFT;
        dossier.client = client;
        dossier.priority = priority;
        dossier.apply(details);
        return dossier;
    }

    public void update(Client client, DossierDetails details, DossierPriority priority) {
        assertEditable();
        this.client = client;
        this.priority = priority;
        apply(details);
    }

    /**
     * Reflet de l'affectation LEAD active, maintenu exclusivement par le service d'affectation
     * (recherche et listes rapides sans jointure sur l'historique des affectations).
     */
    public void setLeadAgent(User lead) {
        this.assignedUser = lead;
    }

    /** À n'appeler qu'après validation de la transition par le service. */
    public void changeStatus(DossierStatus newStatus, Instant now) {
        assertEditable();
        this.status = newStatus;
        this.closedAt = newStatus == DossierStatus.CLOSED ? now : null;
    }

    public void archive(Instant now) {
        if (archivedAt != null) {
            return;
        }
        if (!status.isTerminal()) {
            throw new BusinessException(TransitErrorCode.DOSSIER_NOT_ARCHIVABLE,
                    "Seul un dossier clôturé ou annulé peut être archivé (statut actuel : %s).".formatted(status));
        }
        this.archivedAt = now;
    }

    public boolean isArchived() {
        return archivedAt != null;
    }

    public boolean isEditable() {
        return !status.isTerminal() && archivedAt == null;
    }

    public void assertEditable() {
        if (!isEditable()) {
            throw new BusinessException(TransitErrorCode.DOSSIER_NOT_EDITABLE,
                    "Le dossier %s est %s : il n'est plus modifiable.".formatted(dossierNumber,
                            isArchived() ? "archivé" : status == DossierStatus.CLOSED ? "clôturé" : "annulé"));
        }
    }

    private void apply(DossierDetails details) {
        this.dossierType = details.dossierType();
        this.transportMode = details.transportMode();
        this.operationType = details.operationType();
        this.subject = details.subject();
        this.goodsDescription = details.goodsDescription();
        this.originCountry = details.originCountry();
        this.destinationCountry = details.destinationCountry();
        this.portOfLoading = details.portOfLoading();
        this.portOfDischarge = details.portOfDischarge();
        this.vesselName = details.vesselName();
        this.departureDate = details.departureDate();
        this.arrivalDate = details.arrivalDate();
        this.estimatedDeliveryDate = details.estimatedDeliveryDate();
        this.actualDeliveryDate = details.actualDeliveryDate();
        this.notes = details.notes();
    }

    /** Données descriptives d'un dossier, déjà normalisées et validées par le service. */
    public record DossierDetails(
            DossierType dossierType,
            TransportMode transportMode,
            String operationType,
            String subject,
            String goodsDescription,
            String originCountry,
            String destinationCountry,
            String portOfLoading,
            String portOfDischarge,
            String vesselName,
            LocalDate departureDate,
            LocalDate arrivalDate,
            LocalDate estimatedDeliveryDate,
            LocalDate actualDeliveryDate,
            String notes) {
    }
}
