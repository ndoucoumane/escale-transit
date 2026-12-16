package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.AttachContainerRequest;
import com.escale.transit.dto.request.UpdateDossierContainerRequest;
import com.escale.transit.dto.response.ContainerDetailResponse;
import com.escale.transit.dto.response.ContainerResponse;
import com.escale.transit.dto.response.DossierContainerResponse;
import com.escale.transit.dto.response.FreeTimeAlertResponse;
import com.escale.transit.service.ContainerService;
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

@Tag(name = "Conteneurs", description = """
        Référentiel des conteneurs (numéro ISO 6346) et rattachements aux dossiers. Un conteneur ne peut être \
        rattaché qu'à un seul dossier en cours (409 CONTAINER_IN_USE).""")
@RestController
@RequestMapping("/api/v1/transit")
public class ContainerController {

    private final ContainerService containerService;

    public ContainerController(ContainerService containerService) {
        this.containerService = containerService;
    }

    @Operation(summary = "Conteneurs d'un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/dossiers/{dossierId}/containers")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<DossierContainerResponse>> listForDossier(@PathVariable UUID dossierId) {
        return ApiResponse.success(containerService.listForDossier(dossierId));
    }

    @Operation(summary = "Rattacher un conteneur", description = """
            Enregistre le conteneur s'il est inconnu (type et taille requis) ou réutilise l'existant \
            (409 CONTAINER_MISMATCH si les caractéristiques diffèrent). Requiert TRANSIT_DOSSIER_UPDATE.""")
    @PostMapping("/dossiers/{dossierId}/containers")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<ApiResponse<DossierContainerResponse>> attach(@PathVariable UUID dossierId,
                                                                        @Valid @RequestBody AttachContainerRequest request) {
        DossierContainerResponse association = containerService.attach(dossierId, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/dossiers/%s/containers/%s".formatted(dossierId, association.id())))
                .body(ApiResponse.success("Conteneur rattaché", association));
    }

    @Operation(summary = "Modifier un rattachement", description = """
            Scellé, marchandise, poids, colis, dates et franchise (surestaries, détention). \
            Requiert TRANSIT_DOSSIER_UPDATE.""")
    @PutMapping("/dossiers/{dossierId}/containers/{associationId}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<DossierContainerResponse> update(@PathVariable UUID dossierId, @PathVariable UUID associationId,
                                                        @Valid @RequestBody UpdateDossierContainerRequest request) {
        return ApiResponse.success("Rattachement modifié", containerService.updateAssociation(dossierId, associationId, request));
    }

    @Operation(summary = "Détacher un conteneur",
            description = "Dossier en cours uniquement ; le conteneur reste au référentiel. Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/dossiers/{dossierId}/containers/{associationId}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<Void> detach(@PathVariable UUID dossierId, @PathVariable UUID associationId) {
        containerService.detach(dossierId, associationId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Alertes de franchise", description = """
            Conteneurs des dossiers suivis (ouverts, en cours, bloqués ou terminés) dont la franchise de surestaries \
            ou de détention arrive à échéance (délai d'alerte, 3 jours par défaut) ou est dépassée. Dépassements en \
            tête. Requiert TRANSIT_DOSSIER_READ.""")
    @GetMapping("/containers/free-time-alerts")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<FreeTimeAlertResponse>> freeTimeAlerts() {
        return ApiResponse.success(containerService.freeTimeAlerts());
    }

    @Operation(summary = "Rechercher des conteneurs par numéro", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/containers/search")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<ContainerResponse>> search(
            @RequestParam @NotBlank String number,
            @ParameterObject @PageableDefault(size = 20, sort = "containerNumber") Pageable pageable) {
        return ApiResponse.success(containerService.search(number, pageable));
    }

    @Operation(summary = "Consulter un conteneur", description = "Avec ses rattachements les plus récents. Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/containers/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<ContainerDetailResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(containerService.get(id));
    }
}
