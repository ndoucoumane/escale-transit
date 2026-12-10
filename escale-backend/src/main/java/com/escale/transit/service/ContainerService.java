package com.escale.transit.service;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.dto.request.AttachContainerRequest;
import com.escale.transit.dto.request.UpdateDossierContainerRequest;
import com.escale.transit.dto.response.ContainerDetailResponse;
import com.escale.transit.dto.response.ContainerResponse;
import com.escale.transit.dto.response.DossierContainerResponse;
import com.escale.transit.entity.Container;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.entity.DossierContainer.LoadDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.ContainerRepository;
import com.escale.transit.repository.DossierContainerRepository;
import com.escale.transit.validation.ContainerNumbers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conteneurs et rattachements aux dossiers.
 *
 * <p>Règles : numéro ISO 6346 (chiffre de contrôle vérifié, désactivable) ; un conteneur est enregistré
 * une seule fois puis réutilisé ; il ne peut être rattaché qu'à un seul dossier en cours à la fois ;
 * le poids brut ne peut dépasser la masse maximale connue du conteneur.
 */
@Service
@Transactional(readOnly = true)
public class ContainerService {

    /** Statuts dans lesquels un dossier « occupe » ses conteneurs. Livré (COMPLETED) libère le conteneur. */
    static final Set<DossierStatus> OCCUPYING_STATUSES =
            EnumSet.of(DossierStatus.DRAFT, DossierStatus.OPEN, DossierStatus.IN_PROGRESS, DossierStatus.BLOCKED);
    private static final Set<String> SORTABLE_FIELDS = Set.of("containerNumber", "createdAt");
    private static final int MAX_USAGES_RETURNED = 50;
    private static final Set<Integer> SIZES = Set.of(10, 20, 40, 45);
    private static final Logger log = LoggerFactory.getLogger(ContainerService.class);

    private final ContainerRepository containerRepository;
    private final DossierContainerRepository associationRepository;
    private final TransitDossierFinder dossiers;
    private final boolean verifyCheckDigit;

    public ContainerService(ContainerRepository containerRepository, DossierContainerRepository associationRepository,
                            TransitDossierFinder dossiers,
                            @Value("${escale.transit.container.verify-check-digit:true}") boolean verifyCheckDigit) {
        this.containerRepository = containerRepository;
        this.associationRepository = associationRepository;
        this.dossiers = dossiers;
        this.verifyCheckDigit = verifyCheckDigit;
    }

    // ---------------------------------------------------------------- consultation

    public List<DossierContainerResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        return associationRepository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(association -> TransitDocumentMapper.toResponse(association, dossier))
                .toList();
    }

    public ContainerDetailResponse get(UUID containerId) {
        Container container = containerRepository.findById(containerId)
                .orElseThrow(() -> ResourceNotFoundException.of("Conteneur", containerId));
        List<ContainerDetailResponse.Usage> usages = associationRepository
                .findByContainerIdOrderByCreatedAtDesc(containerId, PageRequest.of(0, MAX_USAGES_RETURNED)).stream()
                .map(association -> new ContainerDetailResponse.Usage(
                        association.getId(),
                        association.getDossier().getId(),
                        association.getDossier().getDossierNumber(),
                        association.getDossier().getStatus(),
                        association.getSealNumber(),
                        association.getCreatedAt()))
                .toList();
        return new ContainerDetailResponse(TransitDocumentMapper.toResponse(container), usages);
    }

    /** Recherche par fragment de numéro (séparateurs et casse ignorés). */
    public PageResponse<ContainerResponse> search(String number, Pageable pageable) {
        String fragment = TransitReferences.searchFragment(number).replaceAll("[-./]", "");
        return PageResponse.from(
                containerRepository.findByContainerNumberContaining(fragment,
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                TransitDocumentMapper::toResponse);
    }

    // ---------------------------------------------------------------- rattachement

    @Transactional
    public DossierContainerResponse attach(UUID dossierId, AttachContainerRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        String number = ContainerNumbers.normalize(request.containerNumber(), verifyCheckDigit, "containerNumber");
        Container container = containerRepository.lockByContainerNumber(number)
                .map(existing -> reconcile(existing, request))
                .orElseGet(() -> containerRepository.save(register(number, request)));

        if (associationRepository.existsByDossierIdAndContainerId(dossierId, container.getId())) {
            throw new DuplicateResourceException("Le conteneur %s est déjà rattaché au dossier %s."
                    .formatted(number, dossier.getDossierNumber()));
        }
        List<String> otherDossiers =
                associationRepository.findOtherDossiersUsing(container.getId(), dossierId, OCCUPYING_STATUSES);
        if (!otherDossiers.isEmpty()) {
            throw new BusinessException(TransitErrorCode.CONTAINER_IN_USE,
                    "Le conteneur %s est déjà rattaché au dossier en cours %s.".formatted(number, otherDossiers.get(0)));
        }
        LoadDetails load = normalize(request.sealNumber(), request.goodsDescription(), request.grossWeightKg(),
                request.packageCount(), container);
        DossierContainer association = associationRepository.saveAndFlush(DossierContainer.attach(dossier, container, load));
        log.info("Conteneur {} rattaché au dossier {}", number, dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(association, dossier);
    }

    @Transactional
    public DossierContainerResponse updateAssociation(UUID dossierId, UUID associationId,
                                                      UpdateDossierContainerRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DossierContainer association = findAssociation(dossierId, associationId);
        OptimisticVersion.check(association, request.version(),
                "Le conteneur " + association.getContainer().getContainerNumber());
        association.update(normalize(request.sealNumber(), request.goodsDescription(), request.grossWeightKg(),
                request.packageCount(), association.getContainer()));
        associationRepository.flush();
        return TransitDocumentMapper.toResponse(association, dossier);
    }

    /** Correction de saisie sur un dossier en cours ; le conteneur reste au référentiel. */
    @Transactional
    public void detach(UUID dossierId, UUID associationId) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DossierContainer association = findAssociation(dossierId, associationId);
        associationRepository.delete(association);
        log.info("Conteneur {} détaché du dossier {}", association.getContainer().getContainerNumber(),
                dossier.getDossierNumber());
    }

    // ---------------------------------------------------------------- règles

    private Container register(String number, AttachContainerRequest request) {
        if (request.containerType() == null || request.sizeFeet() == null) {
            throw ValidationException.ofField(request.containerType() == null ? "containerType" : "sizeFeet",
                    "Conteneur inconnu : le type et la taille sont obligatoires pour l'enregistrer.");
        }
        validateSize(request.sizeFeet());
        validateWeights(request.tareWeightKg(), request.maxWeightKg());
        return Container.register(number, request.containerType(), request.sizeFeet().shortValue(),
                request.tareWeightKg(), request.maxWeightKg());
    }

    /** Un conteneur existant n'est jamais modifié silencieusement : toute contradiction est signalée. */
    private static Container reconcile(Container existing, AttachContainerRequest request) {
        if (request.containerType() != null && request.containerType() != existing.getContainerType()) {
            throw mismatch(existing, "type " + existing.getContainerType());
        }
        if (request.sizeFeet() != null && request.sizeFeet() != existing.getSizeFeet().intValue()) {
            throw mismatch(existing, "taille " + existing.getSizeFeet() + " pieds");
        }
        if (isDifferent(existing.getTareWeightKg(), request.tareWeightKg())) {
            throw mismatch(existing, "tare " + existing.getTareWeightKg() + " kg");
        }
        if (isDifferent(existing.getMaxWeightKg(), request.maxWeightKg())) {
            throw mismatch(existing, "masse maximale " + existing.getMaxWeightKg() + " kg");
        }
        validateWeights(request.tareWeightKg() != null ? request.tareWeightKg() : existing.getTareWeightKg(),
                request.maxWeightKg() != null ? request.maxWeightKg() : existing.getMaxWeightKg());
        existing.completeWeights(request.tareWeightKg(), request.maxWeightKg());
        return existing;
    }

    private static LoadDetails normalize(String seal, String goods, BigDecimal grossWeight, Integer packages,
                                         Container container) {
        if (grossWeight != null && container.getMaxWeightKg() != null
                && grossWeight.compareTo(container.getMaxWeightKg()) > 0) {
            throw ValidationException.ofField("grossWeightKg", "Le poids brut dépasse la masse maximale du conteneur (%s kg)."
                    .formatted(container.getMaxWeightKg()));
        }
        String normalizedSeal = TextNormalizer.collapseWhitespace(seal);
        return new LoadDetails(normalizedSeal == null ? null : normalizedSeal.toUpperCase(Locale.ROOT),
                TextNormalizer.trimToNull(goods), grossWeight, packages);
    }

    private static void validateSize(int sizeFeet) {
        if (!SIZES.contains(sizeFeet)) {
            throw ValidationException.ofField("sizeFeet", "Taille non standard : 10, 20, 40 ou 45 pieds.");
        }
    }

    private static void validateWeights(BigDecimal tare, BigDecimal max) {
        if (tare != null && max != null && tare.compareTo(max) >= 0) {
            throw ValidationException.ofField("tareWeightKg", "La tare doit être inférieure à la masse maximale.");
        }
    }

    private static boolean isDifferent(BigDecimal known, BigDecimal provided) {
        return known != null && provided != null && known.compareTo(provided) != 0;
    }

    private static BusinessException mismatch(Container existing, String known) {
        return new BusinessException(TransitErrorCode.CONTAINER_MISMATCH,
                "Le conteneur %s est déjà enregistré avec : %s.".formatted(existing.getContainerNumber(), known));
    }

    private DossierContainer findAssociation(UUID dossierId, UUID associationId) {
        return associationRepository.findByIdAndDossierId(associationId, dossierId)
                .orElseThrow(() -> ResourceNotFoundException.of("Rattachement de conteneur", associationId));
    }
}
