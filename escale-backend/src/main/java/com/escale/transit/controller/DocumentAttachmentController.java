package com.escale.transit.controller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.response.AttachmentDownload;
import com.escale.transit.dto.response.AttachmentResponse;
import com.escale.transit.enums.AttachmentOwnerType;
import com.escale.transit.service.DocumentAttachmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Pièces jointes des déclarations, BL, LTA et frais : un jeu d'endpoints par élément, pour que chaque ajout
 * ou suppression exige la permission de modification de cet élément.
 */
@Tag(name = "Pièces jointes", description = "PDF, PNG ou JPEG de 10 Mo au plus, 20 par élément. "
        + "Aucun ajout ni suppression sur un dossier terminé.")
@RestController
@RequestMapping("/api/v1/transit")
public class DocumentAttachmentController {

    private static final String READ = "hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')";
    private static final String UPDATE = "hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')";
    private static final String FEE_MANAGE = "hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')";

    private final DocumentAttachmentService attachmentService;

    public DocumentAttachmentController(DocumentAttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    // ---------------------------------------------------------------- déclarations

    @Operation(summary = "Pièces jointes d'une déclaration", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/declarations/{id}/attachments")
    @PreAuthorize(READ)
    public ApiResponse<List<AttachmentResponse>> listForDeclaration(@PathVariable UUID id) {
        return ApiResponse.success(attachmentService.list(AttachmentOwnerType.DECLARATION, id));
    }

    @Operation(summary = "Joindre un fichier à une déclaration", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping(path = "/declarations/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(UPDATE)
    public ResponseEntity<ApiResponse<AttachmentResponse>> uploadToDeclaration(@PathVariable UUID id,
                                                                               @RequestPart("file") MultipartFile file) {
        return created(AttachmentOwnerType.DECLARATION, id, file);
    }

    @Operation(summary = "Retirer une pièce jointe d'une déclaration", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/declarations/{id}/attachments/{attachmentId}")
    @PreAuthorize(UPDATE)
    public ResponseEntity<Void> deleteFromDeclaration(@PathVariable UUID id, @PathVariable UUID attachmentId) {
        attachmentService.delete(AttachmentOwnerType.DECLARATION, id, attachmentId);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- BL

    @Operation(summary = "Pièces jointes d'un BL", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/bills-of-lading/{id}/attachments")
    @PreAuthorize(READ)
    public ApiResponse<List<AttachmentResponse>> listForBillOfLading(@PathVariable UUID id) {
        return ApiResponse.success(attachmentService.list(AttachmentOwnerType.BILL_OF_LADING, id));
    }

    @Operation(summary = "Joindre un fichier à un BL", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping(path = "/bills-of-lading/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(UPDATE)
    public ResponseEntity<ApiResponse<AttachmentResponse>> uploadToBillOfLading(@PathVariable UUID id,
                                                                                @RequestPart("file") MultipartFile file) {
        return created(AttachmentOwnerType.BILL_OF_LADING, id, file);
    }

    @Operation(summary = "Retirer une pièce jointe d'un BL", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/bills-of-lading/{id}/attachments/{attachmentId}")
    @PreAuthorize(UPDATE)
    public ResponseEntity<Void> deleteFromBillOfLading(@PathVariable UUID id, @PathVariable UUID attachmentId) {
        attachmentService.delete(AttachmentOwnerType.BILL_OF_LADING, id, attachmentId);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- LTA

    @Operation(summary = "Pièces jointes d'une LTA", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/air-waybills/{id}/attachments")
    @PreAuthorize(READ)
    public ApiResponse<List<AttachmentResponse>> listForAirWaybill(@PathVariable UUID id) {
        return ApiResponse.success(attachmentService.list(AttachmentOwnerType.AIR_WAYBILL, id));
    }

    @Operation(summary = "Joindre un fichier à une LTA", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping(path = "/air-waybills/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(UPDATE)
    public ResponseEntity<ApiResponse<AttachmentResponse>> uploadToAirWaybill(@PathVariable UUID id,
                                                                              @RequestPart("file") MultipartFile file) {
        return created(AttachmentOwnerType.AIR_WAYBILL, id, file);
    }

    @Operation(summary = "Retirer une pièce jointe d'une LTA", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/air-waybills/{id}/attachments/{attachmentId}")
    @PreAuthorize(UPDATE)
    public ResponseEntity<Void> deleteFromAirWaybill(@PathVariable UUID id, @PathVariable UUID attachmentId) {
        attachmentService.delete(AttachmentOwnerType.AIR_WAYBILL, id, attachmentId);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- frais

    @Operation(summary = "Pièces jointes d'un frais", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/fees/{id}/attachments")
    @PreAuthorize(READ)
    public ApiResponse<List<AttachmentResponse>> listForFee(@PathVariable UUID id) {
        return ApiResponse.success(attachmentService.list(AttachmentOwnerType.FEE, id));
    }

    @Operation(summary = "Joindre un fichier à un frais", description = "Requiert TRANSIT_FEE_MANAGE.")
    @PostMapping(path = "/fees/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(FEE_MANAGE)
    public ResponseEntity<ApiResponse<AttachmentResponse>> uploadToFee(@PathVariable UUID id,
                                                                       @RequestPart("file") MultipartFile file) {
        return created(AttachmentOwnerType.FEE, id, file);
    }

    @Operation(summary = "Retirer une pièce jointe d'un frais", description = "Requiert TRANSIT_FEE_MANAGE.")
    @DeleteMapping("/fees/{id}/attachments/{attachmentId}")
    @PreAuthorize(FEE_MANAGE)
    public ResponseEntity<Void> deleteFromFee(@PathVariable UUID id, @PathVariable UUID attachmentId) {
        attachmentService.delete(AttachmentOwnerType.FEE, id, attachmentId);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- téléchargement

    @Operation(summary = "Télécharger une pièce jointe", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/attachments/{attachmentId}/content")
    @PreAuthorize(READ)
    public ResponseEntity<byte[]> download(@PathVariable UUID attachmentId) {
        AttachmentDownload file = attachmentService.download(attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }

    private ResponseEntity<ApiResponse<AttachmentResponse>> created(AttachmentOwnerType ownerType, UUID ownerId,
                                                                    MultipartFile file) {
        AttachmentResponse attachment;
        try {
            attachment = attachmentService.upload(ownerType, ownerId, file.getOriginalFilename(), file.getBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("Lecture du fichier reçu impossible", e);
        }
        return ResponseEntity.created(URI.create("/api/v1/transit/attachments/" + attachment.id() + "/content"))
                .body(ApiResponse.success("Pièce jointe ajoutée", attachment));
    }
}
