package com.escale.transit.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.dto.request.BadResubmissionRequest;
import com.escale.transit.dto.request.BadReturnRequest;
import com.escale.transit.dto.request.DossierFeeRequest;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.entity.BadReturn;
import com.escale.transit.entity.DossierFee;
import com.escale.transit.entity.DossierFee.FeeDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.BescStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.FeePaymentStatus;
import com.escale.transit.enums.FeeType;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.BadReturnRepository;
import com.escale.transit.repository.DossierFeeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Frais d'un dossier. Aucune modification sur un dossier terminé ; un frais réglé ne se supprime pas,
 * il doit d'abord repasser « à payer ». Sur un dossier d'import, la facture BAD devient « BAD / BSC » :
 * montants BAD et BSC séparés (total = leur somme) et suivi du traitement du BESC, qui peut être renvoyé
 * pour être complété (historique des renvois) avant d'être validé.
 */
@Service
@Transactional(readOnly = true)
public class DossierFeeService {

    static final String DEFAULT_CURRENCY = "XOF";
    private static final Logger log = LoggerFactory.getLogger(DossierFeeService.class);

    private final DossierFeeRepository repository;
    private final BadReturnRepository returns;
    private final TransitDossierFinder dossiers;
    private final Clock clock;
    private final ZoneId businessZone;

    public DossierFeeService(DossierFeeRepository repository, BadReturnRepository returns,
                             TransitDossierFinder dossiers, Clock clock, ZoneId businessZone) {
        this.repository = repository;
        this.returns = returns;
        this.dossiers = dossiers;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    public List<DossierFeeResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        Map<UUID, List<BadReturn>> byFee = returns.findByFeeDossierIdOrderByReturnedOnAscCreatedAtAsc(dossierId).stream()
                .collect(Collectors.groupingBy(r -> r.getFee().getId()));
        return repository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(fee -> TransitDocumentMapper.toResponse(fee, dossier, byFee.getOrDefault(fee.getId(), List.of())))
                .toList();
    }

    public DossierFeeResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public DossierFeeResponse create(UUID dossierId, DossierFeeRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        DossierFee fee = repository.saveAndFlush(DossierFee.create(dossier, normalize(request, dossier, null)));
        log.info("Frais {} ajouté au dossier {}", fee.getFeeType(), dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(fee, dossier, List.of());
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
        fee.update(normalize(request, dossier, fee.getBescStatus()));
        repository.flush();
        return toResponse(fee);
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

    /** Renvoi d'une facture BAD / BSC en cours de traitement : elle passe « renvoyée » jusqu'à sa resoumission. */
    @Transactional
    public DossierFeeResponse returnBad(UUID id, BadReturnRequest request) {
        DossierFee fee = find(id);
        fee.getDossier().assertEditable();
        if (fee.getBescStatus() != BescStatus.IN_PROGRESS) {
            throw new BusinessException(TransitErrorCode.BAD_RETURN_NOT_ALLOWED, switch (fee.getBescStatus()) {
                case null -> "Seule une facture BAD / BSC d'import peut être renvoyée.";
                case RETURNED -> "Cette facture est déjà renvoyée : marquez-la resoumise avant un nouveau renvoi.";
                default -> "Cette facture est validée : elle ne peut plus être renvoyée.";
            });
        }
        TransitReferences.notInFuture(request.returnedOn(), clock, businessZone, "returnedOn");
        returns.save(BadReturn.create(fee, request.returnedOn(), request.returnedBy(),
                TextNormalizer.trimToNull(request.reason())));
        fee.markReturned();
        repository.flush();
        log.info("Facture BAD / BSC {} renvoyée ({})", fee.getId(), request.returnedBy());
        return toResponse(fee);
    }

    /** Facture complétée et resoumise : le renvoi est clos et le traitement reprend. */
    @Transactional
    public DossierFeeResponse resubmitBad(UUID id, BadResubmissionRequest request) {
        DossierFee fee = find(id);
        fee.getDossier().assertEditable();
        BadReturn open = returns.findByFeeIdAndResubmittedOnIsNull(id)
                .filter(r -> fee.getBescStatus() == BescStatus.RETURNED)
                .orElseThrow(() -> new BusinessException(TransitErrorCode.BAD_RETURN_NOT_ALLOWED,
                        "Aucun renvoi en attente pour cette facture."));
        TransitReferences.notInFuture(request.resubmittedOn(), clock, businessZone, "resubmittedOn");
        if (request.resubmittedOn().isBefore(open.getReturnedOn())) {
            throw ValidationException.ofField("resubmittedOn", "La resoumission précède le renvoi.");
        }
        open.resubmit(request.resubmittedOn());
        fee.markResubmitted();
        repository.flush();
        return toResponse(fee);
    }

    private DossierFeeResponse toResponse(DossierFee fee) {
        return TransitDocumentMapper.toResponse(fee, fee.getDossier(),
                returns.findByFeeIdOrderByReturnedOnAscCreatedAtAsc(fee.getId()));
    }

    /**
     * Statut de traitement saisi dans le formulaire. « Renvoyé » ne s'y choisit pas et ne s'y quitte pas :
     * il passe par le renvoi puis la resoumission, qui tiennent l'historique.
     */
    private static BescStatus bescStatus(DossierFeeRequest request, BescStatus current) {
        BescStatus requested = request.bescStatus();
        if (current == BescStatus.RETURNED) {
            if (requested != null && requested != BescStatus.RETURNED) {
                throw ValidationException.ofField("bescStatus",
                        "La facture est renvoyée : marquez-la resoumise une fois complétée.");
            }
            return BescStatus.RETURNED;
        }
        if (requested == BescStatus.RETURNED) {
            throw ValidationException.ofField("bescStatus", "Signalez le renvoi avec son motif.");
        }
        return requested != null ? requested : BescStatus.IN_PROGRESS;
    }

    private FeeDetails normalize(DossierFeeRequest request, TransitDossier dossier, BescStatus currentBesc) {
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
        boolean badBsc = isBadBsc(request.feeType(), dossier);
        BigDecimal amount = badBsc ? badBscTotal(request) : request.amount();
        if (amount == null) {
            throw ValidationException.ofField("amount", "Saisissez le montant.");
        }
        return new FeeDetails(
                request.feeType(),
                typePrecision(request),
                amount,
                badBsc ? request.badAmount() : null,
                badBsc ? request.bscAmount() : null,
                badBsc ? bescStatus(request, currentBesc) : null,
                request.currency() == null ? DEFAULT_CURRENCY : request.currency().toUpperCase(Locale.ROOT),
                TextNormalizer.collapseWhitespace(request.reference()),
                TextNormalizer.collapseWhitespace(request.payee()),
                request.feeDate(),
                status,
                paidDate,
                TextNormalizer.trimToNull(request.notes()));
    }

    /** Facture BAD d'un dossier d'import : elle porte aussi le BSC. */
    static boolean isBadBsc(FeeType feeType, TransitDossier dossier) {
        return feeType == FeeType.BAD_INVOICE && dossier.getDossierType() == DossierType.IMPORT;
    }

    /** Total BAD + BSC : le montant BAD est obligatoire, le BSC facultatif ; le montant saisi est ignoré. */
    private static BigDecimal badBscTotal(DossierFeeRequest request) {
        if (request.badAmount() == null) {
            throw ValidationException.ofField("badAmount", "Saisissez le montant de la facture BAD.");
        }
        return request.bscAmount() == null ? request.badAmount() : request.badAmount().add(request.bscAmount());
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
