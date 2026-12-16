package com.escale.transit.service;

import java.util.List;
import java.util.UUID;

import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import com.escale.transit.dto.request.ShippingLineFreeTimeRequest;
import com.escale.transit.dto.response.ShippingLineFreeTimeResponse;
import com.escale.transit.entity.ShippingLineFreeTime;
import com.escale.transit.entity.ShippingLineFreeTime.Terms;
import com.escale.transit.repository.ShippingLineFreeTimeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Grille de franchise par compagnie maritime : une ligne par armateur, nom unique sans tenir compte de la casse. */
@Service
@Transactional(readOnly = true)
public class ShippingLineFreeTimeService {

    private static final Logger log = LoggerFactory.getLogger(ShippingLineFreeTimeService.class);

    private final ShippingLineFreeTimeRepository repository;

    public ShippingLineFreeTimeService(ShippingLineFreeTimeRepository repository) {
        this.repository = repository;
    }

    public List<ShippingLineFreeTimeResponse> list() {
        return repository.findAllByOrderByShippingLineAsc().stream().map(ShippingLineFreeTimeService::toResponse).toList();
    }

    @Transactional
    public ShippingLineFreeTimeResponse create(ShippingLineFreeTimeRequest request) {
        Terms terms = normalize(request);
        if (repository.existsByShippingLineIgnoreCase(terms.shippingLine())) {
            throw duplicate(terms.shippingLine());
        }
        ShippingLineFreeTime line = repository.saveAndFlush(ShippingLineFreeTime.create(terms));
        log.info("Franchise de {} ajoutée à la grille", line.getShippingLine());
        return toResponse(line);
    }

    @Transactional
    public ShippingLineFreeTimeResponse update(UUID id, ShippingLineFreeTimeRequest request) {
        if (request.version() == null) {
            throw ValidationException.ofField("version", "La version lue est obligatoire pour une modification.");
        }
        ShippingLineFreeTime line = find(id);
        OptimisticVersion.check(line, request.version(), "La franchise de " + line.getShippingLine());
        Terms terms = normalize(request);
        if (repository.existsByShippingLineIgnoreCaseAndIdNot(terms.shippingLine(), id)) {
            throw duplicate(terms.shippingLine());
        }
        line.update(terms);
        repository.flush();
        return toResponse(line);
    }

    @Transactional
    public void delete(UUID id) {
        ShippingLineFreeTime line = find(id);
        repository.delete(line);
        log.info("Franchise de {} retirée de la grille", line.getShippingLine());
    }

    private ShippingLineFreeTime find(UUID id) {
        return repository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Franchise d'armateur", id));
    }

    private static Terms normalize(ShippingLineFreeTimeRequest request) {
        return new Terms(TextNormalizer.collapseWhitespace(request.shippingLine()), request.demurrageFreeDays(),
                request.demurrageDailyRate(), request.detentionFreeDays(), request.detentionDailyRate(),
                TextNormalizer.trimToNull(request.notes()));
    }

    private static DuplicateResourceException duplicate(String shippingLine) {
        return new DuplicateResourceException("La compagnie %s figure déjà dans la grille.".formatted(shippingLine));
    }

    private static ShippingLineFreeTimeResponse toResponse(ShippingLineFreeTime line) {
        return new ShippingLineFreeTimeResponse(line.getId(), line.getShippingLine(), line.getDemurrageFreeDays(),
                line.getDemurrageDailyRate(), line.getDetentionFreeDays(), line.getDetentionDailyRate(),
                line.getNotes(), line.getUpdatedAt(), line.getVersion());
    }
}
