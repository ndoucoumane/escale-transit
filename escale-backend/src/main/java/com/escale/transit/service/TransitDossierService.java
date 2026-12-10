package com.escale.transit.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.escale.client.entity.Client;
import com.escale.client.repository.ClientRepository;
import com.escale.common.exception.BusinessException;
import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.FieldViolation;
import com.escale.common.exception.ForbiddenException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.common.validation.CountryCodes;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.dto.request.ChangeDossierStatusRequest;
import com.escale.transit.dto.request.CreateTransitDossierRequest;
import com.escale.transit.dto.request.UpdateTransitDossierRequest;
import com.escale.transit.dto.response.DossierStatusHistoryResponse;
import com.escale.transit.dto.response.TransitDossierResponse;
import com.escale.transit.entity.DossierStatusHistory;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.entity.TransitDossier.DossierDetails;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import com.escale.transit.mapper.TransitDossierMapper;
import com.escale.transit.repository.DossierStatusHistoryRepository;
import com.escale.transit.repository.TransitDossierRepository;
import com.escale.transit.specification.TransitDossierSearchCriteria;
import com.escale.transit.specification.TransitDossierSpecifications;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cycle de vie des dossiers de transit. Toute création et tout changement de statut produisent,
 * dans la même transaction, une entrée d'historique.
 */
@Service
@Transactional(readOnly = true)
public class TransitDossierService {

    public static final Set<String> SORTABLE_FIELDS = Set.of("dossierNumber", "createdAt", "updatedAt",
            "departureDate", "arrivalDate", "estimatedDeliveryDate", "priorityRank");

    private static final Logger log = LoggerFactory.getLogger(TransitDossierService.class);

    private final TransitDossierRepository dossierRepository;
    private final DossierStatusHistoryRepository historyRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final DossierNumberGenerator numberGenerator;
    private final Clock clock;
    private final ZoneId businessZone;

    public TransitDossierService(TransitDossierRepository dossierRepository,
                                 DossierStatusHistoryRepository historyRepository, ClientRepository clientRepository,
                                 UserRepository userRepository, DossierNumberGenerator numberGenerator, Clock clock,
                                 ZoneId businessZone) {
        this.dossierRepository = dossierRepository;
        this.historyRepository = historyRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.numberGenerator = numberGenerator;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    // ---------------------------------------------------------------- consultation

    public TransitDossierResponse get(UUID id) {
        return TransitDossierMapper.toResponse(findDossier(id));
    }

    public TransitDossierResponse getByNumber(String dossierNumber) {
        String normalized = dossierNumber.trim().toUpperCase(Locale.ROOT);
        return dossierRepository.findByDossierNumber(normalized)
                .map(TransitDossierMapper::toResponse)
                .orElseThrow(() -> ResourceNotFoundException.of("Dossier", normalized));
    }

    public PageResponse<TransitDossierResponse> search(TransitDossierSearchCriteria criteria, Pageable pageable) {
        validateRanges(criteria);
        return PageResponse.from(
                dossierRepository.findAll(TransitDossierSpecifications.matching(criteria, businessZone),
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                TransitDossierMapper::toResponse);
    }

    /** Dossiers d'un client, archivés compris : c'est l'historique complet de la relation client. */
    public PageResponse<TransitDossierResponse> searchForClient(UUID clientId, TransitDossierSearchCriteria criteria,
                                                                Pageable pageable) {
        if (!clientRepository.existsById(clientId)) {
            throw ResourceNotFoundException.of("Client", clientId);
        }
        return search(criteria.withClient(clientId), pageable);
    }

    public List<DossierStatusHistoryResponse> history(UUID dossierId) {
        if (!dossierRepository.existsById(dossierId)) {
            throw ResourceNotFoundException.of("Dossier", dossierId);
        }
        return historyRepository.findByDossierIdOrderByEntryOrderAsc(dossierId).stream()
                .map(TransitDossierMapper::toResponse)
                .toList();
    }

    // ---------------------------------------------------------------- création / modification

    @Transactional
    public TransitDossierResponse create(AuthenticatedUser actor, CreateTransitDossierRequest request) {
        Client client = findClient(request.clientId());
        if (!client.isActive()) {
            throw new BusinessException(TransitErrorCode.CLIENT_INACTIVE,
                    "Le client %s est désactivé : il ne peut pas recevoir de nouveau dossier.".formatted(client.getCode()));
        }
        DossierDetails details = normalize(request.dossierType(), request.transportMode(), request.operationType(),
                request.subject(), request.goodsDescription(), request.originCountry(), request.destinationCountry(),
                request.portOfLoading(), request.portOfDischarge(), request.vesselName(), request.departureDate(),
                request.arrivalDate(), request.estimatedDeliveryDate(), null, request.notes());
        User assignee = resolveAssignee(request.assignedUserId());
        DossierPriority priority = request.priority() != null ? request.priority() : DossierPriority.NORMAL;

        TransitDossier dossier = dossierRepository.save(
                TransitDossier.create(numberGenerator.next(), client, details, priority, assignee));
        recordHistory(dossier, null, DossierStatus.DRAFT, null, actor);
        dossierRepository.flush();
        log.info("Dossier {} créé pour le client {}", dossier.getDossierNumber(), client.getCode());
        return TransitDossierMapper.toResponse(dossier);
    }

    @Transactional
    public TransitDossierResponse update(UUID id, UpdateTransitDossierRequest request) {
        TransitDossier dossier = findDossier(id);
        dossier.assertEditable();
        OptimisticVersion.check(dossier, request.version(), "Le dossier " + dossier.getDossierNumber());

        Client client = dossier.getClient();
        if (!client.getId().equals(request.clientId())) {
            client = findClient(request.clientId());
            if (!client.isActive()) {
                throw new BusinessException(TransitErrorCode.CLIENT_INACTIVE,
                        "Le client %s est désactivé : le dossier ne peut pas lui être rattaché.".formatted(client.getCode()));
            }
        }
        DossierDetails details = normalize(request.dossierType(), request.transportMode(), request.operationType(),
                request.subject(), request.goodsDescription(), request.originCountry(), request.destinationCountry(),
                request.portOfLoading(), request.portOfDischarge(), request.vesselName(), request.departureDate(),
                request.arrivalDate(), request.estimatedDeliveryDate(), request.actualDeliveryDate(), request.notes());

        dossier.update(client, details, request.priority(), resolveAssignee(request.assignedUserId()));
        dossierRepository.flush();
        log.info("Dossier {} modifié", dossier.getDossierNumber());
        return TransitDossierMapper.toResponse(dossier);
    }

    // ---------------------------------------------------------------- statut et archivage

    @Transactional
    public TransitDossierResponse changeStatus(AuthenticatedUser actor, UUID id, ChangeDossierStatusRequest request) {
        TransitDossier dossier = findDossier(id);
        dossier.assertEditable();
        OptimisticVersion.check(dossier, request.version(), "Le dossier " + dossier.getDossierNumber());

        DossierStatus from = dossier.getStatus();
        DossierStatus to = request.status();
        if (!DossierStatusPolicy.isAllowed(from, to)) {
            throw new BusinessException(TransitErrorCode.INVALID_STATUS_TRANSITION,
                    "Transition %s → %s non autorisée. Transitions possibles depuis %s : %s."
                            .formatted(from, to, from, DossierStatusPolicy.allowedFrom(from)));
        }
        if (DossierStatusPolicy.requiresClosePermission(from, to) && !actor.hasPermission(Permissions.TRANSIT_DOSSIER_CLOSE)) {
            throw new ForbiddenException(CommonErrorCode.INSUFFICIENT_PRIVILEGES,
                    "La transition %s → %s est réservée aux responsables (TRANSIT_DOSSIER_CLOSE).".formatted(from, to));
        }
        String reason = TextNormalizer.trimToNull(request.reason());
        if (reason == null && DossierStatusPolicy.requiresReason(from, to)) {
            throw ValidationException.ofField("reason", "Un motif est obligatoire pour la transition %s → %s.".formatted(from, to));
        }

        dossier.changeStatus(to, clock.instant());
        recordHistory(dossier, from, to, reason, actor);
        dossierRepository.flush();
        log.info("Dossier {} : {} → {}", dossier.getDossierNumber(), from, to);
        return TransitDossierMapper.toResponse(dossier);
    }

    /** Idempotent. Réservé aux dossiers clôturés ou annulés ; un dossier archivé n'est plus modifiable. */
    @Transactional
    public TransitDossierResponse archive(UUID id) {
        TransitDossier dossier = findDossier(id);
        if (!dossier.isArchived()) {
            dossier.archive(clock.instant());
            dossierRepository.flush();
            log.info("Dossier {} archivé", dossier.getDossierNumber());
        }
        return TransitDossierMapper.toResponse(dossier);
    }

    // ---------------------------------------------------------------- règles

    private DossierDetails normalize(DossierType dossierType, TransportMode transportMode, String operationType,
                                     String subject, String goodsDescription, String originCountry,
                                     String destinationCountry, String portOfLoading, String portOfDischarge,
                                     String vesselName, LocalDate departureDate, LocalDate arrivalDate,
                                     LocalDate estimatedDeliveryDate, LocalDate actualDeliveryDate, String notes) {
        validateDates(departureDate, arrivalDate, estimatedDeliveryDate, actualDeliveryDate);
        return new DossierDetails(
                dossierType,
                transportMode,
                TextNormalizer.collapseWhitespace(operationType),
                TextNormalizer.collapseWhitespace(subject),
                TextNormalizer.trimToNull(goodsDescription),
                CountryCodes.normalizeOrNull(originCountry, "originCountry"),
                CountryCodes.normalizeOrNull(destinationCountry, "destinationCountry"),
                TextNormalizer.collapseWhitespace(portOfLoading),
                TextNormalizer.collapseWhitespace(portOfDischarge),
                TextNormalizer.collapseWhitespace(vesselName),
                departureDate,
                arrivalDate,
                estimatedDeliveryDate,
                actualDeliveryDate,
                TextNormalizer.trimToNull(notes));
    }

    private void validateDates(LocalDate departure, LocalDate arrival, LocalDate estimatedDelivery,
                               LocalDate actualDelivery) {
        List<FieldViolation> violations = new ArrayList<>();
        if (departure != null && arrival != null && arrival.isBefore(departure)) {
            violations.add(new FieldViolation("arrivalDate", "La date d'arrivée précède la date de départ."));
        }
        if (departure != null && estimatedDelivery != null && estimatedDelivery.isBefore(departure)) {
            violations.add(new FieldViolation("estimatedDeliveryDate", "La livraison prévue précède la date de départ."));
        }
        if (departure != null && actualDelivery != null && actualDelivery.isBefore(departure)) {
            violations.add(new FieldViolation("actualDeliveryDate", "La livraison effective précède la date de départ."));
        }
        if (actualDelivery != null && actualDelivery.isAfter(clock.instant().atZone(businessZone).toLocalDate())) {
            violations.add(new FieldViolation("actualDeliveryDate", "La livraison effective ne peut pas être dans le futur."));
        }
        if (!violations.isEmpty()) {
            throw new ValidationException("Les dates du dossier sont incohérentes.", violations);
        }
    }

    private static void validateRanges(TransitDossierSearchCriteria criteria) {
        List<FieldViolation> violations = new ArrayList<>();
        checkRange(violations, "createdFrom", criteria.createdFrom(), criteria.createdTo());
        checkRange(violations, "arrivalFrom", criteria.arrivalFrom(), criteria.arrivalTo());
        checkRange(violations, "deliveryFrom", criteria.deliveryFrom(), criteria.deliveryTo());
        if (!violations.isEmpty()) {
            throw new ValidationException("Période de recherche invalide.", violations);
        }
    }

    private static void checkRange(List<FieldViolation> violations, String field, LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            violations.add(new FieldViolation(field, "La date de début doit précéder la date de fin."));
        }
    }

    /** L'agent principal doit être un utilisateur actif habilité à traiter des dossiers. */
    private User resolveAssignee(UUID userId) {
        if (userId == null) {
            return null;
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ValidationException.ofField("assignedUserId", "Utilisateur inconnu : " + userId));
        if (!user.isEnabled()) {
            throw ValidationException.ofField("assignedUserId", "L'utilisateur %s est désactivé.".formatted(user.getEmail()));
        }
        if (!userRepository.findPermissionCodes(userId).contains(Permissions.TRANSIT_DOSSIER_UPDATE)) {
            throw ValidationException.ofField("assignedUserId",
                    "L'utilisateur %s n'est pas habilité à traiter des dossiers.".formatted(user.getEmail()));
        }
        return user;
    }

    private void recordHistory(TransitDossier dossier, DossierStatus from, DossierStatus to, String reason,
                               AuthenticatedUser actor) {
        Instant now = clock.instant();
        historyRepository.save(DossierStatusHistory.record(dossier, from, to, reason,
                userRepository.getReferenceById(actor.userId()), now));
    }

    private Client findClient(UUID clientId) {
        return clientRepository.findById(clientId)
                .orElseThrow(() -> ValidationException.ofField("clientId", "Client inconnu : " + clientId));
    }

    private TransitDossier findDossier(UUID id) {
        return dossierRepository.findWithRelationsById(id).orElseThrow(() -> ResourceNotFoundException.of("Dossier", id));
    }
}
