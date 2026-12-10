package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.BillOfLadingRequest;
import com.escale.transit.dto.response.BillOfLadingResponse;
import com.escale.transit.service.BillOfLadingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Connaissements (BL)", description = "Numéro unique au sein d'un dossier. Aucune modification sur un dossier terminé.")
@RestController
@RequestMapping("/api/v1/transit")
public class BillOfLadingController {

    private final BillOfLadingService billOfLadingService;

    public BillOfLadingController(BillOfLadingService billOfLadingService) {
        this.billOfLadingService = billOfLadingService;
    }

    @Operation(summary = "BL d'un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/dossiers/{dossierId}/bills-of-lading")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<BillOfLadingResponse>> listForDossier(@PathVariable UUID dossierId) {
        return ApiResponse.success(billOfLadingService.listForDossier(dossierId));
    }

    @Operation(summary = "Ajouter un BL", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping("/dossiers/{dossierId}/bills-of-lading")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<ApiResponse<BillOfLadingResponse>> create(@PathVariable UUID dossierId,
                                                                    @Valid @RequestBody BillOfLadingRequest request) {
        BillOfLadingResponse bl = billOfLadingService.create(dossierId, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/bills-of-lading/" + bl.id()))
                .body(ApiResponse.success("BL ajouté", bl));
    }

    @Operation(summary = "Rechercher des BL par numéro", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/bills-of-lading")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<BillOfLadingResponse>> search(
            @RequestParam @NotBlank String number,
            @ParameterObject @PageableDefault(size = 20, sort = "blNumber") Pageable pageable) {
        return ApiResponse.success(billOfLadingService.searchByNumber(number, pageable));
    }

    @Operation(summary = "Consulter un BL", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/bills-of-lading/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<BillOfLadingResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(billOfLadingService.get(id));
    }

    @Operation(summary = "Modifier un BL", description = "Version obligatoire. Requiert TRANSIT_DOSSIER_UPDATE.")
    @PutMapping("/bills-of-lading/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<BillOfLadingResponse> update(@PathVariable UUID id, @Valid @RequestBody BillOfLadingRequest request) {
        return ApiResponse.success("BL modifié", billOfLadingService.update(id, request));
    }

    @Operation(summary = "Retirer un BL", description = "Dossier en cours uniquement. Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/bills-of-lading/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        billOfLadingService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
