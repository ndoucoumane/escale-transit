package com.escale.transit.mapper;

import java.util.Set;

import com.escale.client.mapper.ClientMapper;
import com.escale.transit.dto.response.DossierStatusHistoryResponse;
import com.escale.transit.dto.response.TransitDossierResponse;
import com.escale.transit.entity.DossierStatusHistory;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.service.DossierStatusPolicy;
import com.escale.user.mapper.UserMapper;

public final class TransitDossierMapper {

    private TransitDossierMapper() {
    }

    public static TransitDossierResponse toResponse(TransitDossier dossier) {
        return new TransitDossierResponse(
                dossier.getId(),
                dossier.getDossierNumber(),
                ClientMapper.toSummary(dossier.getClient()),
                dossier.getDossierType(),
                dossier.getTransportMode(),
                dossier.getOperationType(),
                dossier.getSubject(),
                dossier.getGoodsDescription(),
                dossier.getOriginCountry(),
                dossier.getDestinationCountry(),
                dossier.getPortOfLoading(),
                dossier.getPortOfDischarge(),
                dossier.getShippingLine(),
                dossier.getVesselName(),
                dossier.getDepartureDate(),
                dossier.getArrivalDate(),
                dossier.getEstimatedDeliveryDate(),
                dossier.getActualDeliveryDate(),
                dossier.getStatus(),
                dossier.isArchived() ? Set.of() : DossierStatusPolicy.allowedFrom(dossier.getStatus()),
                UserMapper.toSummary(dossier.getAssignedUser()),
                dossier.isEditable(),
                dossier.isArchived(),
                dossier.getClosedAt(),
                dossier.getArchivedAt(),
                dossier.getNotes(),
                dossier.getCreatedBy(),
                dossier.getCreatedAt(),
                dossier.getUpdatedAt(),
                dossier.getVersion());
    }

    public static DossierStatusHistoryResponse toResponse(DossierStatusHistory entry) {
        return new DossierStatusHistoryResponse(
                entry.getId(),
                entry.getOldStatus(),
                entry.getNewStatus(),
                entry.getReason(),
                UserMapper.toSummary(entry.getChangedBy()),
                entry.getChangedAt());
    }
}
