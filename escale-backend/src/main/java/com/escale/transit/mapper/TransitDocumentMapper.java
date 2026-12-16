package com.escale.transit.mapper;

import java.util.List;

import com.escale.transit.dto.response.AirWaybillResponse;
import com.escale.transit.dto.response.AttachmentResponse;
import com.escale.transit.dto.response.BadReturnResponse;
import com.escale.transit.dto.response.BillOfLadingResponse;
import com.escale.transit.dto.response.ContainerResponse;
import com.escale.transit.dto.response.CustomsDeclarationResponse;
import com.escale.transit.dto.response.DossierAssignmentResponse;
import com.escale.transit.dto.response.DossierContainerResponse;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.entity.AirWaybill;
import com.escale.transit.entity.BadReturn;
import com.escale.transit.entity.BillOfLading;
import com.escale.transit.entity.Container;
import com.escale.transit.entity.CustomsDeclaration;
import com.escale.transit.entity.DossierAssignment;
import com.escale.transit.entity.DossierContainer;
import com.escale.transit.entity.DocumentAttachment;
import com.escale.transit.entity.DossierFee;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.service.FreeTimeCalculator;
import com.escale.user.mapper.UserMapper;

/**
 * Conversion des éléments rattachés à un dossier. Le dossier est passé explicitement :
 * l'appelant le détient déjà, ce qui évite un chargement par élément dans les listes.
 */
public final class TransitDocumentMapper {

    private TransitDocumentMapper() {
    }

    public static CustomsDeclarationResponse toResponse(CustomsDeclaration declaration, TransitDossier dossier) {
        return new CustomsDeclarationResponse(
                declaration.getId(),
                dossier.getId(),
                dossier.getDossierNumber(),
                declaration.getDeclarationNumber(),
                declaration.getDeclarationDate(),
                declaration.getCustomsOffice(),
                declaration.getCustomsRegime(),
                declaration.getCustomsStatus(),
                declaration.getCustomsCircuit(),
                declaration.getCustomsReference(),
                declaration.getNotes(),
                declaration.isDeletable(),
                declaration.getCreatedAt(),
                declaration.getUpdatedAt(),
                declaration.getVersion());
    }

    public static BillOfLadingResponse toResponse(BillOfLading bl, TransitDossier dossier) {
        return new BillOfLadingResponse(
                bl.getId(),
                dossier.getId(),
                dossier.getDossierNumber(),
                bl.getBlNumber(),
                bl.getBlType(),
                bl.getShippingCompany(),
                bl.getVesselName(),
                bl.getPortOfLoading(),
                bl.getPortOfDischarge(),
                bl.getShipmentDate(),
                bl.getArrivalDate(),
                bl.getFreightTerms(),
                bl.getFreightPayableAt(),
                bl.getCreatedAt(),
                bl.getUpdatedAt(),
                bl.getVersion());
    }

    public static AirWaybillResponse toResponse(AirWaybill awb, TransitDossier dossier) {
        return new AirWaybillResponse(
                awb.getId(),
                dossier.getId(),
                dossier.getDossierNumber(),
                awb.getAwbNumber(),
                awb.getAwbType(),
                awb.getAirline(),
                awb.getFlightNumber(),
                awb.getAirportOfDeparture(),
                awb.getAirportOfDestination(),
                awb.getFlightDate(),
                awb.getArrivalDate(),
                awb.getPackageCount(),
                awb.getGrossWeightKg(),
                awb.getChargeableWeightKg(),
                awb.getCreatedAt(),
                awb.getUpdatedAt(),
                awb.getVersion());
    }

    public static DossierFeeResponse toResponse(DossierFee fee, TransitDossier dossier, List<BadReturn> returns) {
        return new DossierFeeResponse(
                fee.getId(),
                dossier.getId(),
                dossier.getDossierNumber(),
                fee.getFeeType(),
                fee.getFeeTypeOther(),
                fee.getAmount(),
                fee.getBadAmount(),
                fee.getBscAmount(),
                fee.getBescStatus(),
                fee.getCurrency(),
                fee.getReference(),
                fee.getPayee(),
                fee.getFeeDate(),
                fee.getPaymentStatus(),
                fee.getPaidDate(),
                fee.getNotes(),
                returns.stream().map(TransitDocumentMapper::toResponse).toList(),
                fee.isDeletable(),
                fee.getCreatedAt(),
                fee.getUpdatedAt(),
                fee.getVersion());
    }

    public static BadReturnResponse toResponse(BadReturn badReturn) {
        return new BadReturnResponse(
                badReturn.getId(),
                badReturn.getReturnedOn(),
                badReturn.getReturnedBy(),
                badReturn.getReason(),
                badReturn.getResubmittedOn(),
                badReturn.getCreatedAt());
    }

    public static AttachmentResponse toResponse(DocumentAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOwnerType(),
                attachment.getOwnerId(),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                attachment.getSha256(),
                attachment.getCreatedAt());
    }

    public static ContainerResponse toResponse(Container container) {
        return new ContainerResponse(
                container.getId(),
                container.getContainerNumber(),
                container.getContainerType(),
                container.getSizeFeet(),
                container.getTareWeightKg(),
                container.getMaxWeightKg(),
                container.getCreatedAt());
    }

    public static DossierContainerResponse toResponse(DossierContainer association, TransitDossier dossier,
                                                      FreeTimeCalculator freeTime) {
        return new DossierContainerResponse(
                association.getId(),
                dossier.getId(),
                toResponse(association.getContainer()),
                association.getSealNumber(),
                association.getGoodsDescription(),
                association.getGrossWeightKg(),
                association.getPackageCount(),
                association.getDischargeDate(),
                association.getDemurrageFreeDays(),
                association.getDemurrageDailyRate(),
                association.getPortExitDate(),
                association.getDetentionFreeDays(),
                association.getDetentionDailyRate(),
                association.getEmptyReturnDate(),
                freeTime.demurrage(association),
                freeTime.detention(association),
                association.getCreatedAt(),
                association.getUpdatedAt(),
                association.getVersion());
    }

    public static DossierAssignmentResponse toResponse(DossierAssignment assignment, TransitDossier dossier) {
        return new DossierAssignmentResponse(
                assignment.getId(),
                dossier.getId(),
                UserMapper.toSummary(assignment.getUser()),
                assignment.getRoleInDossier(),
                UserMapper.toSummary(assignment.getAssignedBy()),
                assignment.getAssignedAt(),
                UserMapper.toSummary(assignment.getUnassignedBy()),
                assignment.getUnassignedAt(),
                assignment.isActive());
    }
}
