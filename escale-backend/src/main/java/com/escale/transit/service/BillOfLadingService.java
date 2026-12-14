package com.escale.transit.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.dto.request.BillOfLadingRequest;
import com.escale.transit.dto.response.BillOfLadingResponse;
import com.escale.transit.entity.BillOfLading;
import com.escale.transit.entity.BillOfLading.BillOfLadingDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.BillOfLadingType;
import com.escale.transit.enums.FreightTerms;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.BillOfLadingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connaissements d'un dossier. Numéro unique au sein du dossier (un BL master peut concerner plusieurs
 * dossiers) ; aucune modification possible sur un dossier terminé.
 */
@Service
@Transactional(readOnly = true)
public class BillOfLadingService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("blNumber", "shipmentDate", "arrivalDate", "createdAt");
    private static final Logger log = LoggerFactory.getLogger(BillOfLadingService.class);

    private final BillOfLadingRepository repository;
    private final TransitDossierFinder dossiers;

    public BillOfLadingService(BillOfLadingRepository repository, TransitDossierFinder dossiers) {
        this.repository = repository;
        this.dossiers = dossiers;
    }

    public List<BillOfLadingResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        return repository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(bl -> TransitDocumentMapper.toResponse(bl, dossier))
                .toList();
    }

    public BillOfLadingResponse get(UUID id) {
        BillOfLading bl = find(id);
        return TransitDocumentMapper.toResponse(bl, bl.getDossier());
    }

    public PageResponse<BillOfLadingResponse> searchByNumber(String number, Pageable pageable) {
        return PageResponse.from(
                repository.findByBlNumberContaining(TransitReferences.searchFragment(number),
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                bl -> TransitDocumentMapper.toResponse(bl, bl.getDossier()));
    }

    @Transactional
    public BillOfLadingResponse create(UUID dossierId, BillOfLadingRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        BillOfLadingDetails details = normalize(request);
        if (repository.existsByDossierIdAndBlNumber(dossierId, details.blNumber())) {
            throw duplicate(details, dossier);
        }
        BillOfLading bl = repository.saveAndFlush(BillOfLading.create(dossier, details));
        log.info("BL {} ajouté au dossier {}", details.blNumber(), dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(bl, dossier);
    }

    @Transactional
    public BillOfLadingResponse update(UUID id, BillOfLadingRequest request) {
        if (request.version() == null) {
            throw ValidationException.ofField("version", "La version lue est obligatoire pour une modification.");
        }
        BillOfLading bl = find(id);
        TransitDossier dossier = bl.getDossier();
        dossier.assertEditable();
        OptimisticVersion.check(bl, request.version(), "Le BL " + bl.getBlNumber());
        BillOfLadingDetails details = normalize(request);
        if (repository.existsByDossierIdAndBlNumberAndIdNot(dossier.getId(), details.blNumber(), id)) {
            throw duplicate(details, dossier);
        }
        bl.update(details);
        repository.flush();
        return TransitDocumentMapper.toResponse(bl, dossier);
    }

    /** Correction de saisie sur un dossier en cours ; impossible une fois le dossier terminé. */
    @Transactional
    public void delete(UUID id) {
        BillOfLading bl = find(id);
        bl.getDossier().assertEditable();
        repository.delete(bl);
        log.info("BL {} retiré du dossier {}", bl.getBlNumber(), bl.getDossier().getDossierNumber());
    }

    private static BillOfLadingDetails normalize(BillOfLadingRequest request) {
        if (request.shipmentDate() != null && request.arrivalDate() != null
                && request.arrivalDate().isBefore(request.shipmentDate())) {
            throw ValidationException.ofField("arrivalDate", "La date d'arrivée précède la date d'embarquement.");
        }
        return new BillOfLadingDetails(
                TransitReferences.documentNumber(request.blNumber(), "blNumber"),
                request.blType(),
                typePrecision(request),
                TextNormalizer.collapseWhitespace(request.shippingCompany()),
                TextNormalizer.collapseWhitespace(request.vesselName()),
                TextNormalizer.collapseWhitespace(request.portOfLoading()),
                TextNormalizer.collapseWhitespace(request.portOfDischarge()),
                request.shipmentDate(),
                request.arrivalDate(),
                request.freightTerms(),
                freightPayableAt(request));
    }

    /**
     * Précision du type : obligatoire pour OTHER ; pour MASTER et HOUSE elle est effacée, ce qui couvre aussi
     * le passage d'OTHER à un type standard.
     */
    private static String typePrecision(BillOfLadingRequest request) {
        if (request.blType() != BillOfLadingType.OTHER) {
            return null;
        }
        String precision = TextNormalizer.collapseWhitespace(request.blTypeOther());
        if (precision == null) {
            throw ValidationException.ofField("blTypeOther", "Précisez le type de connaissement.");
        }
        return precision;
    }

    /** Lieu de paiement du fret : obligatoire pour PAYABLE_ELSEWHERE, effacé pour les autres conditions. */
    private static String freightPayableAt(BillOfLadingRequest request) {
        if (request.freightTerms() != FreightTerms.PAYABLE_ELSEWHERE) {
            return null;
        }
        String place = TextNormalizer.collapseWhitespace(request.freightPayableAt());
        if (place == null) {
            throw ValidationException.ofField("freightPayableAt", "Précisez le lieu de paiement du fret.");
        }
        return place;
    }

    private static DuplicateResourceException duplicate(BillOfLadingDetails details, TransitDossier dossier) {
        return new DuplicateResourceException("Le BL %s est déjà rattaché au dossier %s."
                .formatted(details.blNumber(), dossier.getDossierNumber()));
    }

    private BillOfLading find(UUID id) {
        return repository.findWithDossierById(id).orElseThrow(() -> ResourceNotFoundException.of("BL", id));
    }
}
