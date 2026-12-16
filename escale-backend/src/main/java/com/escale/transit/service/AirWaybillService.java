package com.escale.transit.service;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.dto.request.AirWaybillRequest;
import com.escale.transit.dto.response.AirWaybillResponse;
import com.escale.transit.entity.AirWaybill;
import com.escale.transit.entity.AirWaybill.AirWaybillDetails;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.AirWaybillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lettres de transport aérien d'un dossier. Numéro unique au sein du dossier (une MAWB de groupage peut
 * concerner plusieurs dossiers) ; aucune modification possible sur un dossier terminé.
 */
@Service
@Transactional(readOnly = true)
public class AirWaybillService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("awbNumber", "flightDate", "arrivalDate", "createdAt");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern FLIGHT_NUMBER = Pattern.compile("^[A-Z0-9]+$");
    private static final Logger log = LoggerFactory.getLogger(AirWaybillService.class);

    private final AirWaybillRepository repository;
    private final TransitDossierFinder dossiers;

    public AirWaybillService(AirWaybillRepository repository, TransitDossierFinder dossiers) {
        this.repository = repository;
        this.dossiers = dossiers;
    }

    public List<AirWaybillResponse> listForDossier(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);
        return repository.findByDossierIdOrderByCreatedAtAsc(dossierId).stream()
                .map(awb -> TransitDocumentMapper.toResponse(awb, dossier))
                .toList();
    }

    public AirWaybillResponse get(UUID id) {
        AirWaybill awb = find(id);
        return TransitDocumentMapper.toResponse(awb, awb.getDossier());
    }

    public PageResponse<AirWaybillResponse> searchByNumber(String number, Pageable pageable) {
        return PageResponse.from(
                repository.findByAwbNumberContaining(TransitReferences.searchFragment(number),
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                awb -> TransitDocumentMapper.toResponse(awb, awb.getDossier()));
    }

    @Transactional
    public AirWaybillResponse create(UUID dossierId, AirWaybillRequest request) {
        TransitDossier dossier = dossiers.requireEditable(dossierId);
        AirWaybillDetails details = normalize(request);
        if (repository.existsByDossierIdAndAwbNumber(dossierId, details.awbNumber())) {
            throw duplicate(details, dossier);
        }
        AirWaybill awb = repository.saveAndFlush(AirWaybill.create(dossier, details));
        log.info("LTA {} ajoutée au dossier {}", details.awbNumber(), dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(awb, dossier);
    }

    @Transactional
    public AirWaybillResponse update(UUID id, AirWaybillRequest request) {
        if (request.version() == null) {
            throw ValidationException.ofField("version", "La version lue est obligatoire pour une modification.");
        }
        AirWaybill awb = find(id);
        TransitDossier dossier = awb.getDossier();
        dossier.assertEditable();
        OptimisticVersion.check(awb, request.version(), "La LTA " + awb.getAwbNumber());
        AirWaybillDetails details = normalize(request);
        if (repository.existsByDossierIdAndAwbNumberAndIdNot(dossier.getId(), details.awbNumber(), id)) {
            throw duplicate(details, dossier);
        }
        awb.update(details);
        repository.flush();
        return TransitDocumentMapper.toResponse(awb, dossier);
    }

    /** Correction de saisie sur un dossier en cours ; impossible une fois le dossier terminé. */
    @Transactional
    public void delete(UUID id) {
        AirWaybill awb = find(id);
        awb.getDossier().assertEditable();
        repository.delete(awb);
        log.info("LTA {} retirée du dossier {}", awb.getAwbNumber(), awb.getDossier().getDossierNumber());
    }

    private static AirWaybillDetails normalize(AirWaybillRequest request) {
        if (request.flightDate() != null && request.arrivalDate() != null
                && request.arrivalDate().isBefore(request.flightDate())) {
            throw ValidationException.ofField("arrivalDate", "La date d'arrivée précède la date du vol.");
        }
        if (request.grossWeightKg() != null && request.chargeableWeightKg() != null
                && request.chargeableWeightKg().compareTo(request.grossWeightKg()) < 0) {
            throw ValidationException.ofField("chargeableWeightKg",
                    "Le poids taxable ne peut pas être inférieur au poids brut.");
        }
        return new AirWaybillDetails(
                TransitReferences.documentNumber(request.awbNumber(), "awbNumber"),
                request.awbType(),
                TextNormalizer.collapseWhitespace(request.airline()),
                flightNumber(request.flightNumber()),
                TextNormalizer.collapseWhitespace(request.airportOfDeparture()),
                TextNormalizer.collapseWhitespace(request.airportOfDestination()),
                request.flightDate(),
                request.arrivalDate(),
                request.packageCount(),
                request.grossWeightKg(),
                request.chargeableWeightKg());
    }

    /** Code compagnie et numéro accolés, en majuscules : « af 718 » devient AF718. */
    private static String flightNumber(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = SPACES.matcher(value.trim()).replaceAll("").toUpperCase(Locale.ROOT);
        if (!FLIGHT_NUMBER.matcher(normalized).matches()) {
            throw ValidationException.ofField("flightNumber", "Seuls les lettres et les chiffres sont autorisés.");
        }
        return normalized;
    }

    private static DuplicateResourceException duplicate(AirWaybillDetails details, TransitDossier dossier) {
        return new DuplicateResourceException("La LTA %s est déjà rattachée au dossier %s."
                .formatted(details.awbNumber(), dossier.getDossierNumber()));
    }

    private AirWaybill find(UUID id) {
        return repository.findWithDossierById(id).orElseThrow(() -> ResourceNotFoundException.of("LTA", id));
    }
}
