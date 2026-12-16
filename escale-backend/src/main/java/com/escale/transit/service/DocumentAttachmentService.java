package com.escale.transit.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.transit.TransitErrorCode;
import com.escale.transit.dto.response.AttachmentDownload;
import com.escale.transit.dto.response.AttachmentResponse;
import com.escale.transit.entity.DocumentAttachment;
import com.escale.transit.entity.DocumentAttachmentContent;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.AttachmentOwnerType;
import com.escale.transit.mapper.TransitDocumentMapper;
import com.escale.transit.repository.AirWaybillRepository;
import com.escale.transit.repository.BillOfLadingRepository;
import com.escale.transit.repository.CustomsDeclarationRepository;
import com.escale.transit.repository.DocumentAttachmentContentRepository;
import com.escale.transit.repository.DocumentAttachmentRepository;
import com.escale.transit.repository.DossierFeeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pièces jointes des déclarations, BL, LTA et frais. Seuls les PDF, PNG et JPEG sont acceptés, reconnus à leur
 * contenu (signature du fichier) et non à leur nom ; 10 Mo et {@value #MAX_PER_OWNER} pièces au plus par
 * élément. Ajout et suppression suivent la règle « dossier modifiable » ; les droits sont vérifiés par
 * le contrôleur selon l'élément (frais : TRANSIT_FEE_MANAGE, sinon TRANSIT_DOSSIER_UPDATE).
 */
@Service
@Transactional(readOnly = true)
public class DocumentAttachmentService {

    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    static final int MAX_PER_OWNER = 20;
    private static final int MAX_FILE_NAME_LENGTH = 255;
    private static final Pattern PATH_PREFIX = Pattern.compile("^.*[/\\\\]");
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("\\p{Cntrl}");
    private static final Logger log = LoggerFactory.getLogger(DocumentAttachmentService.class);

    private final DocumentAttachmentRepository repository;
    private final DocumentAttachmentContentRepository contentRepository;
    private final CustomsDeclarationRepository declarations;
    private final BillOfLadingRepository billsOfLading;
    private final AirWaybillRepository airWaybills;
    private final DossierFeeRepository fees;

    public DocumentAttachmentService(DocumentAttachmentRepository repository,
                                     DocumentAttachmentContentRepository contentRepository,
                                     CustomsDeclarationRepository declarations, BillOfLadingRepository billsOfLading,
                                     AirWaybillRepository airWaybills, DossierFeeRepository fees) {
        this.repository = repository;
        this.contentRepository = contentRepository;
        this.declarations = declarations;
        this.billsOfLading = billsOfLading;
        this.airWaybills = airWaybills;
        this.fees = fees;
    }

    public List<AttachmentResponse> list(AttachmentOwnerType ownerType, UUID ownerId) {
        dossierOf(ownerType, ownerId);
        List<DocumentAttachment> attachments = switch (ownerType) {
            case DECLARATION -> repository.findByDeclarationIdOrderByCreatedAtAsc(ownerId);
            case BILL_OF_LADING -> repository.findByBillOfLadingIdOrderByCreatedAtAsc(ownerId);
            case AIR_WAYBILL -> repository.findByAirWaybillIdOrderByCreatedAtAsc(ownerId);
            case FEE -> repository.findByFeeIdOrderByCreatedAtAsc(ownerId);
        };
        return attachments.stream().map(TransitDocumentMapper::toResponse).toList();
    }

    @Transactional
    public AttachmentResponse upload(AttachmentOwnerType ownerType, UUID ownerId, String originalFileName,
                                     byte[] content) {
        TransitDossier dossier = dossierOf(ownerType, ownerId);
        dossier.assertEditable();
        if (content == null || content.length == 0) {
            throw ValidationException.ofField("file", "Le fichier est vide.");
        }
        if (content.length > MAX_SIZE_BYTES) {
            throw ValidationException.ofField("file", "Le fichier dépasse la taille maximale de 10 Mo.");
        }
        String contentType = detectContentType(content);
        if (contentType == null) {
            throw ValidationException.ofField("file", "Seuls les fichiers PDF, PNG et JPEG sont acceptés.");
        }
        if (count(ownerType, ownerId) >= MAX_PER_OWNER) {
            throw new BusinessException(TransitErrorCode.ATTACHMENT_LIMIT_REACHED,
                    "Cet élément compte déjà %d pièces jointes : supprimez-en une avant d'en ajouter."
                            .formatted(MAX_PER_OWNER));
        }
        DocumentAttachment attachment = repository.saveAndFlush(DocumentAttachment.create(ownerType, ownerId,
                fileName(originalFileName, contentType), contentType, content.length, sha256(content)));
        contentRepository.save(new DocumentAttachmentContent(attachment.getId(), content));
        log.info("Pièce jointe {} ({} octets) ajoutée au dossier {}", attachment.getId(), content.length,
                dossier.getDossierNumber());
        return TransitDocumentMapper.toResponse(attachment);
    }

    public AttachmentDownload download(UUID attachmentId) {
        DocumentAttachment attachment = find(attachmentId);
        DocumentAttachmentContent content = contentRepository.findById(attachmentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Pièce jointe", attachmentId));
        return new AttachmentDownload(attachment.getFileName(), attachment.getContentType(), content.getContent());
    }

    /** Supprime une pièce de l'élément indiqué (une pièce d'un autre élément est introuvable ici). */
    @Transactional
    public void delete(AttachmentOwnerType ownerType, UUID ownerId, UUID attachmentId) {
        DocumentAttachment attachment = find(attachmentId);
        if (attachment.getOwnerType() != ownerType || !attachment.getOwnerId().equals(ownerId)) {
            throw ResourceNotFoundException.of("Pièce jointe", attachmentId);
        }
        dossierOf(ownerType, ownerId).assertEditable();
        repository.delete(attachment);
        log.info("Pièce jointe {} supprimée", attachmentId);
    }

    /** Signature (« magic number ») des seuls formats acceptés ; null pour tout autre contenu. */
    static String detectContentType(byte[] content) {
        if (startsWith(content, 0x25, 0x50, 0x44, 0x46, 0x2D)) {
            return "application/pdf";
        }
        if (startsWith(content, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (startsWith(content, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        return null;
    }

    /** Nom affiché et proposé au téléchargement : sans chemin ni caractère de contrôle, 255 caractères au plus. */
    static String fileName(String original, String contentType) {
        String name = original == null ? "" : CONTROL_CHARACTERS.matcher(PATH_PREFIX.matcher(original).replaceAll(""))
                .replaceAll("").strip();
        if (name.isEmpty()) {
            name = "document" + switch (contentType) {
                case "application/pdf" -> ".pdf";
                case "image/png" -> ".png";
                default -> ".jpg";
            };
        }
        if (name.length() > MAX_FILE_NAME_LENGTH) {
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, MAX_FILE_NAME_LENGTH - extension.length()) + extension;
        }
        return name;
    }

    private static boolean startsWith(byte[] content, int... signature) {
        if (content.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((content[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    private long count(AttachmentOwnerType ownerType, UUID ownerId) {
        return switch (ownerType) {
            case DECLARATION -> repository.countByDeclarationId(ownerId);
            case BILL_OF_LADING -> repository.countByBillOfLadingId(ownerId);
            case AIR_WAYBILL -> repository.countByAirWaybillId(ownerId);
            case FEE -> repository.countByFeeId(ownerId);
        };
    }

    private TransitDossier dossierOf(AttachmentOwnerType ownerType, UUID ownerId) {
        return switch (ownerType) {
            case DECLARATION -> declarations.findWithDossierById(ownerId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Déclaration", ownerId)).getDossier();
            case BILL_OF_LADING -> billsOfLading.findWithDossierById(ownerId)
                    .orElseThrow(() -> ResourceNotFoundException.of("BL", ownerId)).getDossier();
            case AIR_WAYBILL -> airWaybills.findWithDossierById(ownerId)
                    .orElseThrow(() -> ResourceNotFoundException.of("LTA", ownerId)).getDossier();
            case FEE -> fees.findWithDossierById(ownerId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Frais", ownerId)).getDossier();
        };
    }

    private DocumentAttachment find(UUID id) {
        return repository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Pièce jointe", id));
    }
}
