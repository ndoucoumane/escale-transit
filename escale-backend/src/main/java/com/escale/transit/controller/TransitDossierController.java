package com.escale.transit.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.transit.dto.request.ChangeDossierStatusRequest;
import com.escale.transit.dto.request.CreateTransitDossierRequest;
import com.escale.transit.dto.request.UpdateTransitDossierRequest;
import com.escale.transit.dto.response.DossierStatusHistoryResponse;
import com.escale.transit.dto.response.TransitDossierResponse;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import com.escale.transit.service.TransitDossierService;
import com.escale.transit.specification.TransitDossierSearchCriteria;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Dossiers de transit", description = """
        Cycle de vie : DRAFT → OPEN → IN_PROGRESS ⇄ BLOCKED ; IN_PROGRESS → COMPLETED → CLOSED ; \
        annulation possible avant clôture ; réouverture COMPLETED → IN_PROGRESS. CLOSED et CANCELLED sont terminaux.""")
@RestController
@RequestMapping("/api/v1/transit/dossiers")
public class TransitDossierController {

    private final TransitDossierService dossierService;

    public TransitDossierController(TransitDossierService dossierService) {
        this.dossierService = dossierService;
    }

    @Operation(summary = "Rechercher des dossiers", description = """
            Recherche multicritère paginée, dossiers non archivés par défaut. Dates au format AAAA-MM-JJ, bornes incluses. \
            Tri autorisé sur : dossierNumber, createdAt, updatedAt, departureDate, arrivalDate, estimatedDeliveryDate, \
            priorityRank (priorité métier). Requiert TRANSIT_DOSSIER_READ.""")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<TransitDossierResponse>> search(
            @Parameter(description = "Fragment du numéro de dossier") @RequestParam(required = false) String dossierNumber,
            @Parameter(description = "Fragment d'un numéro de déclaration") @RequestParam(required = false) String declarationNumber,
            @Parameter(description = "Fragment d'un numéro de BL") @RequestParam(required = false) String blNumber,
            @Parameter(description = "Fragment d'un numéro de conteneur") @RequestParam(required = false) String containerNumber,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) DossierType dossierType,
            @RequestParam(required = false) TransportMode transportMode,
            @Parameter(description = "Répétable : status=OPEN&status=BLOCKED") @RequestParam(required = false) Set<DossierStatus> status,
            @RequestParam(required = false) DossierPriority priority,
            @Parameter(description = "Agent affecté (principal ou en appui), affectation active")
            @RequestParam(required = false) UUID assignedUserId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate arrivalFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate arrivalTo,
            @Parameter(description = "Livraison effective si connue, sinon prévue")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate deliveryFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate deliveryTo,
            @Parameter(description = "false (défaut) : non archivés ; true : archivés uniquement")
            @RequestParam(defaultValue = "false") boolean archived,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(dossierService.search(new TransitDossierSearchCriteria(dossierNumber,
                declarationNumber, blNumber, containerNumber, clientId,
                dossierType, transportMode, status, priority, assignedUserId, createdFrom, createdTo, arrivalFrom,
                arrivalTo, deliveryFrom, deliveryTo, archived), pageable));
    }

    @Operation(summary = "Consulter un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<TransitDossierResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(dossierService.get(id));
    }

    @Operation(summary = "Consulter un dossier par son numéro", description = "Ex. ESC-2026-00001. Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/reference/{dossierNumber}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<TransitDossierResponse> getByNumber(@PathVariable String dossierNumber) {
        return ApiResponse.success(dossierService.getByNumber(dossierNumber));
    }

    @Operation(summary = "Créer un dossier", description = """
            Numéro attribué par le serveur, statut initial DRAFT. 422 CLIENT_INACTIVE si le client est désactivé. \
            Requiert TRANSIT_DOSSIER_CREATE.""")
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_CREATE + "')")
    public ResponseEntity<ApiResponse<TransitDossierResponse>> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateTransitDossierRequest request) {
        TransitDossierResponse dossier = dossierService.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/dossiers/" + dossier.id()))
                .body(ApiResponse.success("Dossier créé avec succès", dossier));
    }

    @Operation(summary = "Modifier un dossier", description = """
            Exige la version lue (409 CONCURRENT_MODIFICATION). 409 DOSSIER_NOT_EDITABLE si le dossier est clôturé, \
            annulé ou archivé. Requiert TRANSIT_DOSSIER_UPDATE.""")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<TransitDossierResponse> update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                      @PathVariable UUID id,
                                                      @Valid @RequestBody UpdateTransitDossierRequest request) {
        return ApiResponse.success("Dossier modifié avec succès", dossierService.update(actor, id, request));
    }

    @Operation(summary = "Changer le statut d'un dossier", description = """
            409 INVALID_STATUS_TRANSITION si la transition n'est pas prévue. Motif obligatoire pour BLOCKED, CANCELLED \
            et la réouverture. Clôture, annulation et réouverture exigent en plus TRANSIT_DOSSIER_CLOSE. \
            Requiert TRANSIT_DOSSIER_UPDATE.""")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<TransitDossierResponse> changeStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id, @Valid @RequestBody ChangeDossierStatusRequest request) {
        return ApiResponse.success("Statut mis à jour", dossierService.changeStatus(actor, id, request));
    }

    @Operation(summary = "Archiver un dossier",
            description = "Uniquement clôturé ou annulé (409 DOSSIER_NOT_ARCHIVABLE). Idempotent. Requiert TRANSIT_DOSSIER_ARCHIVE.")
    @PatchMapping("/{id}/archive")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_ARCHIVE + "')")
    public ApiResponse<TransitDossierResponse> archive(@PathVariable UUID id) {
        return ApiResponse.success("Dossier archivé", dossierService.archive(id));
    }

    @Operation(summary = "Historique des statuts", description = "Ordre chronologique, création comprise. Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<DossierStatusHistoryResponse>> history(@PathVariable UUID id) {
        return ApiResponse.success(dossierService.history(id));
    }
}
