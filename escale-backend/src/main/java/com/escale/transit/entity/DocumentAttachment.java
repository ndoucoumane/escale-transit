package com.escale.transit.entity;

import java.util.UUID;

import com.escale.common.persistence.AuditableEntity;
import com.escale.transit.enums.AttachmentOwnerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Pièce jointe (PDF, PNG, JPEG) d'une déclaration, d'un BL, d'une LTA ou d'un frais. Le contenu est stocké à part
 * ({@link DocumentAttachmentContent}) ; la pièce est immuable et supprimée avec son élément.
 */
@Getter
@Entity
@Table(name = "document_attachment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentAttachment extends AuditableEntity {

    @Column(name = "declaration_id", updatable = false)
    private UUID declarationId;

    @Column(name = "bill_of_lading_id", updatable = false)
    private UUID billOfLadingId;

    @Column(name = "air_waybill_id", updatable = false)
    private UUID airWaybillId;

    @Column(name = "fee_id", updatable = false)
    private UUID feeId;

    @Column(name = "file_name", nullable = false, updatable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", nullable = false, updatable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256", nullable = false, updatable = false, length = 64)
    private String sha256;

    public static DocumentAttachment create(AttachmentOwnerType ownerType, UUID ownerId, String fileName,
                                            String contentType, long sizeBytes, String sha256) {
        DocumentAttachment attachment = new DocumentAttachment();
        switch (ownerType) {
            case DECLARATION -> attachment.declarationId = ownerId;
            case BILL_OF_LADING -> attachment.billOfLadingId = ownerId;
            case AIR_WAYBILL -> attachment.airWaybillId = ownerId;
            case FEE -> attachment.feeId = ownerId;
        }
        attachment.fileName = fileName;
        attachment.contentType = contentType;
        attachment.sizeBytes = sizeBytes;
        attachment.sha256 = sha256;
        return attachment;
    }

    public AttachmentOwnerType getOwnerType() {
        if (declarationId != null) {
            return AttachmentOwnerType.DECLARATION;
        }
        if (billOfLadingId != null) {
            return AttachmentOwnerType.BILL_OF_LADING;
        }
        return airWaybillId != null ? AttachmentOwnerType.AIR_WAYBILL : AttachmentOwnerType.FEE;
    }

    public UUID getOwnerId() {
        if (declarationId != null) {
            return declarationId;
        }
        if (billOfLadingId != null) {
            return billOfLadingId;
        }
        return airWaybillId != null ? airWaybillId : feeId;
    }
}
