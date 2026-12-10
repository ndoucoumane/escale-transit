package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.CustomsDeclarationRequest;
import com.escale.transit.dto.request.UpdateCustomsDeclarationRequest;
import com.escale.transit.dto.response.CustomsDeclarationResponse;
import com.escale.transit.service.CustomsDeclarationService;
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

@Tag(name = "Déclarations en douane", description = """
        Numéro unique par bureau de douane. Aucune modification sur un dossier clôturé, annulé ou archivé. \
        Une déclaration déposée ne se supprime pas : elle passe en CANCELLED.""")
@RestController
@RequestMapping("/api/v1/transit")
public class CustomsDeclarationController {

    private final CustomsDeclarationService declarationService;

    public CustomsDeclarationController(CustomsDeclarationService declarationService) {
        this.declarationService = declarationService;
    }

    @Operation(summary = "Déclarations d'un dossier", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/dossiers/{dossierId}/declarations")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<CustomsDeclarationResponse>> listForDossier(@PathVariable UUID dossierId) {
        return ApiResponse.success(declarationService.listForDossier(dossierId));
    }

    @Operation(summary = "Ajouter une déclaration",
            description = "409 si le numéro existe déjà pour ce bureau ou si le dossier n'est plus modifiable. Requiert TRANSIT_DOSSIER_UPDATE.")
    @PostMapping("/dossiers/{dossierId}/declarations")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<ApiResponse<CustomsDeclarationResponse>> create(@PathVariable UUID dossierId,
                                                                          @Valid @RequestBody CustomsDeclarationRequest request) {
        CustomsDeclarationResponse declaration = declarationService.create(dossierId, request);
        return ResponseEntity.created(URI.create("/api/v1/transit/declarations/" + declaration.id()))
                .body(ApiResponse.success("Déclaration ajoutée", declaration));
    }

    @Operation(summary = "Rechercher des déclarations par numéro",
            description = "Fragment du numéro (casse et espaces ignorés). Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/declarations")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<PageResponse<CustomsDeclarationResponse>> search(
            @RequestParam @NotBlank String number,
            @ParameterObject @PageableDefault(size = 20, sort = "declarationNumber") Pageable pageable) {
        return ApiResponse.success(declarationService.searchByNumber(number, pageable));
    }

    @Operation(summary = "Consulter une déclaration", description = "Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping("/declarations/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<CustomsDeclarationResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(declarationService.get(id));
    }

    @Operation(summary = "Modifier une déclaration", description = "Version obligatoire. Requiert TRANSIT_DOSSIER_UPDATE.")
    @PutMapping("/declarations/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ApiResponse<CustomsDeclarationResponse> update(@PathVariable UUID id,
                                                          @Valid @RequestBody UpdateCustomsDeclarationRequest request) {
        return ApiResponse.success("Déclaration modifiée", declarationService.update(id, request));
    }

    @Operation(summary = "Supprimer une déclaration brouillon",
            description = "Uniquement au statut DRAFT (sinon 409 DECLARATION_NOT_DELETABLE). Requiert TRANSIT_DOSSIER_UPDATE.")
    @DeleteMapping("/declarations/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_UPDATE + "')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        declarationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
