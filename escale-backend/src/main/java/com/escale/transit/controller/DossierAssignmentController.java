package com.escale.transit.controller;

import java.util.List;
import java.util.UUID;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.transit.dto.request.AssignUserRequest;
import com.escale.transit.dto.response.DossierAssignmentResponse;
import com.escale.transit.dto.response.TransitDossierSummaryResponse;
import com.escale.transit.service.DossierAssignmentService;
import com.escale.transit.service.TransitDossierSummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Affectations", description = """
        Agents affectés aux dossiers : un responsable principal (LEAD) et des agents en appui (SUPPORT). \
        Une affectation retirée est clôturée, jamais supprimée.""")
@RestController
@RequestMapping("/api/v1/transit/dossiers/{dossierId}")
public class DossierAssignmentController {

    private final DossierAssignmentService assignmentService;
    private final TransitDossierSummaryService summaryService;

    public DossierAssignmentController(DossierAssignmentService assignmentService,
                                       TransitDossierSummaryService summaryService) {
        this.assignmentService = assignmentService;
        this.summaryService = summaryService;
    }

    @Operation(summary = "Agents affectés", description = "Actifs par défaut ; includeHistory=true pour l'historique complet. Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/assignments")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<DossierAssignmentResponse>> list(@PathVariable UUID dossierId,
                                                             @RequestParam(defaultValue = "false") boolean includeHistory) {
        return ApiResponse.success(assignmentService.list(dossierId, includeHistory));
    }

    @Operation(summary = "Affecter un agent", description = """
            Idempotent si l'agent a déjà ce rôle ; un nouveau LEAD remplace l'actuel. L'agent doit être actif et \
            habilité (TRANSIT_DOSSIER_UPDATE). Requiert TRANSIT_DOSSIER_ASSIGN.""")
    @PostMapping("/assignments")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_ASSIGN + "')")
    public ApiResponse<DossierAssignmentResponse> assign(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                         @PathVariable UUID dossierId,
                                                         @Valid @RequestBody AssignUserRequest request) {
        return ApiResponse.success("Agent affecté", assignmentService.assign(actor, dossierId, request));
    }

    @Operation(summary = "Retirer une affectation", description = "Clôture l'affectation (conservée dans l'historique). Requiert TRANSIT_DOSSIER_ASSIGN.")
    @DeleteMapping("/assignments/{assignmentId}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_ASSIGN + "')")
    public ApiResponse<DossierAssignmentResponse> unassign(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                           @PathVariable UUID dossierId, @PathVariable UUID assignmentId) {
        return ApiResponse.success("Affectation retirée", assignmentService.unassign(actor, dossierId, assignmentId));
    }

    @Operation(summary = "Synthèse du dossier", description = """
            Agents actifs, déclarations par statut douanier, nombre de BL, conteneurs (nombre, poids brut, colis), \
            dernier changement de statut. Requiert TRANSIT_DOSSIER_READ.""")
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<TransitDossierSummaryResponse> summary(@PathVariable UUID dossierId) {
        return ApiResponse.success(summaryService.summarize(dossierId));
    }
}
