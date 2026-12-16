package com.escale.transit.service;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.escale.client.mapper.ClientMapper;
import com.escale.transit.dto.response.TransitDossierSummaryResponse;
import com.escale.transit.dto.response.TransitDossierSummaryResponse.Assignee;
import com.escale.transit.dto.response.TransitDossierSummaryResponse.Containers;
import com.escale.transit.dto.response.TransitDossierSummaryResponse.Declarations;
import com.escale.transit.dto.response.TransitDossierSummaryResponse.FeeTotal;
import com.escale.transit.dto.response.TransitDossierSummaryResponse.LastStatusChange;
import com.escale.transit.entity.DossierStatusHistory;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.CustomsStatus;
import com.escale.transit.repository.AirWaybillRepository;
import com.escale.transit.repository.BillOfLadingRepository;
import com.escale.transit.repository.CustomsDeclarationRepository;
import com.escale.transit.repository.DossierAssignmentRepository;
import com.escale.transit.repository.DossierContainerRepository;
import com.escale.transit.repository.DossierFeeRepository;
import com.escale.transit.repository.DossierStatusHistoryRepository;
import com.escale.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Synthèse d'un dossier calculée par agrégats SQL (aucun chargement des éléments un à un). */
@Service
@Transactional(readOnly = true)
public class TransitDossierSummaryService {

    private final TransitDossierFinder dossiers;
    private final CustomsDeclarationRepository declarationRepository;
    private final BillOfLadingRepository billOfLadingRepository;
    private final AirWaybillRepository airWaybillRepository;
    private final DossierContainerRepository containerRepository;
    private final DossierAssignmentRepository assignmentRepository;
    private final DossierStatusHistoryRepository historyRepository;
    private final DossierFeeRepository feeRepository;

    public TransitDossierSummaryService(TransitDossierFinder dossiers, CustomsDeclarationRepository declarationRepository,
                                        BillOfLadingRepository billOfLadingRepository,
                                        AirWaybillRepository airWaybillRepository,
                                        DossierContainerRepository containerRepository,
                                        DossierAssignmentRepository assignmentRepository,
                                        DossierStatusHistoryRepository historyRepository,
                                        DossierFeeRepository feeRepository) {
        this.dossiers = dossiers;
        this.declarationRepository = declarationRepository;
        this.billOfLadingRepository = billOfLadingRepository;
        this.airWaybillRepository = airWaybillRepository;
        this.containerRepository = containerRepository;
        this.assignmentRepository = assignmentRepository;
        this.historyRepository = historyRepository;
        this.feeRepository = feeRepository;
    }

    public TransitDossierSummaryResponse summarize(UUID dossierId) {
        TransitDossier dossier = dossiers.require(dossierId);

        Map<CustomsStatus, Long> byStatus = new EnumMap<>(CustomsStatus.class);
        for (Object[] row : declarationRepository.countByStatus(dossierId)) {
            byStatus.put((CustomsStatus) row[0], (Long) row[1]);
        }
        Object[] totals = containerRepository.loadTotals(dossierId).get(0);
        List<Assignee> assignees = assignmentRepository.findByDossierIdAndUnassignedAtIsNullOrderByAssignedAtAsc(dossierId)
                .stream()
                .map(a -> new Assignee(UserMapper.toSummary(a.getUser()), a.getRoleInDossier(), a.getAssignedAt()))
                .toList();
        List<FeeTotal> fees = feeRepository.loadTotalsByCurrency(dossierId).stream()
                .map(row -> {
                    BigDecimal total = toBigDecimal(row[2]);
                    BigDecimal paid = toBigDecimal(row[3]);
                    return new FeeTotal((String) row[0], ((Number) row[1]).longValue(), total, paid, total.subtract(paid));
                })
                .toList();
        List<DossierStatusHistory> history = historyRepository.findByDossierIdOrderByEntryOrderAsc(dossierId);
        DossierStatusHistory last = history.isEmpty() ? null : history.get(history.size() - 1);

        return new TransitDossierSummaryResponse(
                dossier.getId(),
                dossier.getDossierNumber(),
                dossier.getStatus(),
                ClientMapper.toSummary(dossier.getClient()),
                assignees,
                new Declarations(byStatus.values().stream().mapToLong(Long::longValue).sum(), byStatus),
                billOfLadingRepository.countByDossierId(dossierId),
                airWaybillRepository.countByDossierId(dossierId),
                new Containers(((Number) totals[0]).longValue(), toBigDecimal(totals[1]), ((Number) totals[2]).longValue()),
                fees,
                last == null ? null : new LastStatusChange(last.getNewStatus(), last.getChangedAt(),
                        UserMapper.toSummary(last.getChangedBy())),
                dossier.getCreatedAt(),
                dossier.getClosedAt(),
                dossier.isArchived());
    }

    private static BigDecimal toBigDecimal(Object value) {
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
