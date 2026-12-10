package com.escale.transit.controller;

import java.util.Set;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.response.TransitDossierResponse;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.service.TransitDossierService;
import com.escale.transit.specification.TransitDossierSearchCriteria;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dossiers vus depuis un client. Porté par le module transit : le module client n'en dépend pas. */
@Tag(name = "Clients")
@RestController
public class ClientDossierController {

    private final TransitDossierService dossierService;

    public ClientDossierController(TransitDossierService dossierService) {
        this.dossierService = dossierService;
    }

    @Operation(summary = "Dossiers d'un client",
            description = "Historique paginé, archivés compris par défaut. Requiert CLIENT_READ et TRANSIT_DOSSIER_READ.")
    @GetMapping("/api/v1/clients/{clientId}/dossiers")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_READ + "') and hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<TransitDossierResponse>> list(
            @PathVariable UUID clientId,
            @Parameter(description = "Répétable") @RequestParam(required = false) Set<DossierStatus> status,
            @Parameter(description = "Absent : tous ; true / false : archivés ou non")
            @RequestParam(required = false) Boolean archived,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        TransitDossierSearchCriteria criteria = new TransitDossierSearchCriteria(null, null, null, null, null, null,
                null, status, null,
                null, null, null, null, null, null, null, archived);
        return ApiResponse.success(dossierService.searchForClient(clientId, criteria, pageable));
    }
}
