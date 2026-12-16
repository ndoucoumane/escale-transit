package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.BadResubmissionRequest;
import com.escale.transit.dto.request.BadReturnRequest;
import com.escale.transit.dto.request.DossierFeeRequest;
import com.escale.transit.dto.response.DossierFeeResponse;
import com.escale.transit.service.DossierFeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Frais des dossiers", description = "Facture BAD, taxe de port, manutention, BSC, escorte, brigade... "
        + "Aucune modification sur un dossier terminé ; un frais réglé ne se supprime pas.")
@RestController
@RequestMapping("/api/v1/transit")
public class DossierFeeController {

    private final DossierFeeService feeService;

    public DossierFeeController(DossierFeeService feeService) {
        this.feeService = feeService;
    }

    @Operation(summary = "Frais d'un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/dossiers/{dossierId}/fees")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<DossierFeeResponse>> listForDossier(@PathVariable UUID dossierId) {
        return ApiResponse.success(feeService.listForDossier(dossierId));
    }

    @Operation(summary = "Ajouter un frais", description = "Requiert TRANSIT_FEE_MANAGE.")
    @PostMapping("/dossiers/{dossierId}/fees")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')")
    public ResponseEntity<ApiResponse<DossierFeeResponse>> create(@PathVariable UUID dossierId,
                                                                  @Valid @RequestBody DossierFeeRequest request) {
        DossierFeeResponse fee = feeService.create(dossierId, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/fees/" + fee.id()))
                .body(ApiResponse.success("Frais ajouté", fee));
    }

    @Operation(summary = "Consulter un frais", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/fees/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<DossierFeeResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(feeService.get(id));
    }

    @Operation(summary = "Modifier ou régler un frais", description = "Version obligatoire. Requiert TRANSIT_FEE_MANAGE.")
    @PutMapping("/fees/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')")
    public ApiResponse<DossierFeeResponse> update(@PathVariable UUID id, @Valid @RequestBody DossierFeeRequest request) {
        return ApiResponse.success("Frais modifié", feeService.update(id, request));
    }

    @Operation(summary = "Signaler le renvoi d'une facture BAD / BSC",
            description = "Facture en cours de traitement : elle passe « renvoyée » avec son motif. Requiert TRANSIT_FEE_MANAGE.")
    @PostMapping("/fees/{id}/returns")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')")
    public ApiResponse<DossierFeeResponse> returnBad(@PathVariable UUID id, @Valid @RequestBody BadReturnRequest request) {
        return ApiResponse.success("Renvoi enregistré", feeService.returnBad(id, request));
    }

    @Operation(summary = "Resoumettre une facture BAD / BSC complétée",
            description = "Clôt le renvoi en attente ; le traitement repasse en cours. Requiert TRANSIT_FEE_MANAGE.")
    @PostMapping("/fees/{id}/resubmission")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')")
    public ApiResponse<DossierFeeResponse> resubmitBad(@PathVariable UUID id,
                                                       @Valid @RequestBody BadResubmissionRequest request) {
        return ApiResponse.success("Facture resoumise", feeService.resubmitBad(id, request));
    }

    @Operation(summary = "Supprimer un frais", description = "Frais à payer uniquement. Requiert TRANSIT_FEE_MANAGE.")
    @DeleteMapping("/fees/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FEE_MANAGE + "')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        feeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
