package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.AirWaybillRequest;
import com.escale.transit.dto.response.AirWaybillResponse;
import com.escale.transit.service.AirWaybillService;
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

@Tag(name = "Lettres de transport aérien (LTA)",
        description = "Numéro unique au sein d'un dossier. Aucune modification sur un dossier terminé.")
@RestController
@RequestMapping("/api/v1/transit")
public class AirWaybillController {

    private final AirWaybillService airWaybillService;

    public AirWaybillController(AirWaybillService airWaybillService) {
        this.airWaybillService = airWaybillService;
    }

    @Operation(summary = "LTA d'un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/dossiers/{dossierId}/air-waybills")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<AirWaybillResponse>> listForDossier(@PathVariable UUID dossierId) {
        return ApiResponse.success(airWaybillService.listForDossier(dossierId));
    }

    @Operation(summary = "Ajouter une LTA", description = "Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping("/dossiers/{dossierId}/air-waybills")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<ApiResponse<AirWaybillResponse>> create(@PathVariable UUID dossierId,
                                                                  @Valid @RequestBody AirWaybillRequest request) {
        AirWaybillResponse awb = airWaybillService.create(dossierId, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/air-waybills/" + awb.id()))
                .body(ApiResponse.success("LTA ajoutée", awb));
    }

    @Operation(summary = "Rechercher des LTA par numéro", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/air-waybills")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<AirWaybillResponse>> search(
            @RequestParam @NotBlank String number,
            @ParameterObject @PageableDefault(size = 20, sort = "awbNumber") Pageable pageable) {
        return ApiResponse.success(airWaybillService.searchByNumber(number, pageable));
    }

    @Operation(summary = "Consulter une LTA", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/air-waybills/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<AirWaybillResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(airWaybillService.get(id));
    }

    @Operation(summary = "Modifier une LTA", description = "Version obligatoire. Requiert TRANSIT_DOSSIER_UPDATE.")
    @PutMapping("/air-waybills/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<AirWaybillResponse> update(@PathVariable UUID id, @Valid @RequestBody AirWaybillRequest request) {
        return ApiResponse.success("LTA modifiée", airWaybillService.update(id, request));
    }

    @Operation(summary = "Retirer une LTA", description = "Dossier en cours uniquement. Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/air-waybills/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        airWaybillService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
