package com.escale.transit.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

/** Octets d'une pièce jointe, chargés uniquement au téléchargement. */
@Getter
@Entity
@Table(name = "document_attachment_content")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentAttachmentContent implements Persistable<UUID> {

    @Id
    @Column(name = "attachment_id", nullable = false, updatable = false)
    private UUID attachmentId;

    @Column(name = "content", nullable = false, updatable = false)
    private byte[] content;

    /** Contenu jamais modifié après création : évite à Spring Data un SELECT avant l'insertion. */
    @Transient
    private boolean newEntity = true;

    public DocumentAttachmentContent(UUID attachmentId, byte[] content) {
        this.attachmentId = attachmentId;
        this.content = content;
    }

    @Override
    public UUID getId() {
        return attachmentId;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }
}
