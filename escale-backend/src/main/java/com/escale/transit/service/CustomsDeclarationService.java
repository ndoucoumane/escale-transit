package com.escale.transit.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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
import com.escale.transit.dto.request.CustomsDeclarationRequest;
import com.escale.transit.dto.request.UpdateCustomsDeclarationRequest;
import com.escale.transit.dto.response.CustomsDeclarationResponse;
import com.escale.transit.entity.CustomsDeclaration;
import com.escale.transit.entity.CustomsDeclaration.DeclarationDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.CustomsCircuit;
import com.escale.transit.enums.CustomsStatus;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.CustomsDeclarationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Déclarations en douane. Numéro unique par bureau ; ajout, modification et suppression interdits
 * sur un dossier terminé ; une déclaration déposée ne se supprime pas, elle passe en CANCELLED.
 */
@Service
@Transactional(readOnly = true)
public class CustomsDeclarationService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("declarationNumber", "declarationDate", "createdAt");
    private static final Logger log = LoggerFactory.getLogger(CustomsDeclarationService.class);

    private final CustomsDeclarationRepository repository;
    private final TransitDossierFinder dossiers;
    private final Clock clock;
    private final ZoneId businessZone;

    public CustomsDeclarationService(CustomsDeclarationRepository repository, TransitDossierFinder dossiers,
                                     Clock clock, ZoneId businessZone) {
        this.repository = repository;
        this.dossiers = dossiers;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    public List<CustomsDeclarationResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        return repository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(declaration -> TransitDocumentMapper.toResponse(declaration, dossier))
                .toList();
    }

    public CustomsDeclarationResponse get(UUID id) {
        CustomsDeclaration declaration = find(id);
        return TransitDocumentMapper.toResponse(declaration, declaration.getDossier());
    }

    public PageResponse<CustomsDeclarationResponse> searchByNumber(String number, Pageable pageable) {
        return PageResponse.from(
                repository.findByDeclarationNumberContaining(TransitReferences.searchFragment(number),
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                declaration -> TransitDocumentMapper.toResponse(declaration, declaration.getDossier()));
    }

    @Transactional
    public CustomsDeclarationResponse create(UUID dossierId, CustomsDeclarationRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DeclarationDetails details = normalize(request.declarationNumber(), request.declarationDate(),
                request.customsOffice(), request.customsRegime(),
                request.customsStatus() != null ? request.customsStatus() : CustomsStatus.DRAFT,
                request.customsCircuit(), request.customsReference(), request.notes());
        if (repository.existsByCustomsOfficeAndDeclarationNumber(details.customsOffice(), details.declarationNumber())) {
            throw duplicate(details);
        }
        CustomsDeclaration declaration = repository.saveAndFlush(CustomsDeclaration.create(dossier, details));
        log.info("Déclaration {} ajoutée au dossier {}", details.declarationNumber(), dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(declaration, dossier);
    }

    @Transactional
    public CustomsDeclarationResponse update(UUID id, UpdateCustomsDeclarationRequest request) {
        CustomsDeclaration declaration = find(id);
        TransitDossier dossier = declaration.getDossier();
        dossier.assertEditable();
        OptimisticVersion.check(declaration, request.version(), "La déclaration " + declaration.getDeclarationNumber());
        DeclarationDetails details = normalize(request.declarationNumber(), request.declarationDate(),
                request.customsOffice(), request.customsRegime(), request.customsStatus(), request.customsCircuit(),
                request.customsReference(), request.notes());
        if (repository.existsByCustomsOfficeAndDeclarationNumberAndIdNot(details.customsOffice(),
                details.declarationNumber(), id)) {
            throw duplicate(details);
        }
        declaration.update(details);
        repository.flush();
        return TransitDocumentMapper.toResponse(declaration, dossier);
    }

    @Transactional
    public void delete(UUID id) {
        CustomsDeclaration declaration = find(id);
        declaration.getDossier().assertEditable();
        if (!declaration.isDeletable()) {
            throw new BusinessException(TransitErrorCode.DECLARATION_NOT_DELETABLE,
                    "La déclaration %s a été déposée (%s) : passez-la au statut CANCELLED au lieu de la supprimer."
                            .formatted(declaration.getDeclarationNumber(), declaration.getCustomsStatus()));
        }
        repository.delete(declaration);
        log.info("Déclaration brouillon {} supprimée", declaration.getDeclarationNumber());
    }

    private DeclarationDetails normalize(String number, LocalDate date, String office, String regime,
                                         CustomsStatus status, CustomsCircuit circuit, String reference,
                                         String notes) {
        TransitReferences.notInFuture(date, clock, businessZone, "declarationDate");
        if (circuit != null && status == CustomsStatus.DRAFT) {
            throw ValidationException.ofField("customsCircuit",
                    "Le circuit est attribué par la douane après le dépôt de la déclaration.");
        }
        return new DeclarationDetails(
                TransitReferences.documentNumber(number, "declarationNumber"),
                date,
                TransitReferences.upperOrNull(office),
                TransitReferences.upperOrNull(regime),
                status,
                circuit,
                TextNormalizer.trimToNull(reference),
                TextNormalizer.trimToNull(notes));
    }

    private static DuplicateResourceException duplicate(DeclarationDetails details) {
        return new DuplicateResourceException("La déclaration %s existe déjà pour le bureau %s."
                .formatted(details.declarationNumber(), details.customsOffice()));
    }

    private CustomsDeclaration find(UUID id) {
        return repository.findWithDossierById(id).orElseThrow(() -> ResourceNotFoundException.of("Déclaration", id));
    }
}
