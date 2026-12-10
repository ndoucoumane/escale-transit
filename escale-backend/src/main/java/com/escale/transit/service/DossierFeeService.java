package com.escale.transit.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.dto.request.DossierFeeRequest;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.entity.DossierFee;
import com.escale.transit.entity.DossierFee.FeeDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.DossierFeeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Frais d'un dossier. Aucune modification sur un dossier terminé ; un frais réglé ne se supprime pas,
 * il doit d'abord repasser « à payer ».
 */
@Service
@Transactional(readOnly = true)
public class DossierFeeService {

    static final String DEFAULT_CURRENCY = "XOF";
    private static final Logger log = LoggerFactory.getLogger(DossierFeeService.class);

    private final DossierFeeRepository repository;
    private final TransitDossierFinder dossiers;
    private final Clock clock;
    private final ZoneId businessZone;

    public DossierFeeService(DossierFeeRepository repository, TransitDossierFinder dossiers, Clock clock,
                             ZoneId businessZone) {
        this.repository = repository;
        this.dossiers = dossiers;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    public List<DossierFeeResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        return repository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(fee -> TransitDocumentMapper.toResponse(fee, dossier))
                .toList();
    }

    public DossierFeeResponse get(UUID id) {
        DossierFee fee = find(id);
        return TransitDocumentMapper.toResponse(fee, fee.getDossier());
    }

    @Transactional
    public DossierFeeResponse create(UUID dossierId, DossierFeeRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DossierFee fee = repository.saveAndFlush(DossierFee.create(dossier, normalize(request)));
        log.info("Frais {} ajouté au dossier {}", fee.getFeeType(), dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(fee, dossier);
    }

    @Transactional
    public DossierFeeResponse update(UUID id, DossierFeeRequest request) {
        if (request.version() == null) {
            throw ValidationException.ofField("version", "La version lue est obligatoire pour une modification.");
        }
        DossierFee fee = find(id);
        TransitDossier dossier = fee.getDossier();
        dossier.assertEditable();
        OptimisticVersion.check(fee, request.version(), "Le frais");
        fee.update(normalize(request));
        repository.flush();
        return TransitDocumentMapper.toResponse(fee, dossier);
    }

    @Transactional
    public void delete(UUID id) {
        DossierFee fee = find(id);
        fee.getDossier().assertEditable();
        if (!fee.isDeletable()) {
            throw new BusinessException(TransitErrorCode.FEE_NOT_DELETABLE,
                    "Ce frais est réglé : repassez-le « à payer » avant de le supprimer.");
        }
        repository.delete(fee);
        log.info("Frais {} retiré du dossier {}", fee.getFeeType(), fee.getDossier().getDossierNumber());
    }

    private FeeDetails normalize(DossierFeeRequest request) {
        FeePaymentStatus status = request.paymentStatus() != null ? request.paymentStatus() : FeePaymentStatus.TO_PAY;
        TransitReferences.notInFuture(request.feeDate(), clock, businessZone, "feeDate");
        LocalDate paidDate = null;
        if (status == FeePaymentStatus.PAID) {
            paidDate = request.paidDate();
            if (paidDate == null) {
                throw ValidationException.ofField("paidDate", "Indiquez la date de paiement.");
            }
            TransitReferences.notInFuture(paidDate, clock, businessZone, "paidDate");
            if (request.feeDate() != null && paidDate.isBefore(request.feeDate())) {
                throw ValidationException.ofField("paidDate", "La date de paiement précède la date de la facture.");
            }
        }
        return new FeeDetails(
                request.feeType(),
                typePrecision(request),
                request.amount(),
                request.currency() == null ? DEFAULT_CURRENCY : request.currency().toUpperCase(Locale.ROOT),
                TextNormalizer.collapseWhitespace(request.reference()),
                TextNormalizer.collapseWhitespace(request.payee()),
                request.feeDate(),
                status,
                paidDate,
                TextNormalizer.trimToNull(request.notes()));
    }

    /** Précision obligatoire pour OTHER, effacée pour les types standard (comme pour les BL). */
    private static String typePrecision(DossierFeeRequest request) {
        if (request.feeType() != FeeType.OTHER) {
            return null;
        }
        String precision = TextNormalizer.collapseWhitespace(request.feeTypeOther());
        if (precision == null) {
            throw ValidationException.ofField("feeTypeOther", "Précisez la nature du frais.");
        }
        return precision;
    }

    private DossierFee find(UUID id) {
        return repository.findWithDossierById(id).orElseThrow(() -> ResourceNotFoundException.of("Frais", id));
    }
}
