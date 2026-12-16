package com.escale.transit.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.transit.dto.request.ShippingLineFreeTimeRequest;
import com.escale.transit.dto.response.ShippingLineFreeTimeResponse;
import com.escale.transit.service.ShippingLineFreeTimeService;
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

@Tag(name = "Grille de franchise", description = """
        Franchise habituelle de chaque compagnie maritime (jours gratuits et tarifs journaliers en FCFA), \
        utilisée pour préremplir celle des conteneurs.""")
@RestController
@RequestMapping("/api/v1/transit/free-time-grid")
public class ShippingLineFreeTimeController {

    private final ShippingLineFreeTimeService service;

    public ShippingLineFreeTimeController(ShippingLineFreeTimeService service) {
        this.service = service;
    }

    @Operation(summary = "Grille des armateurs", description = "Triée par compagnie. Requiert TRANSIT_DOSSIER_READ.")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_DOSSIER_READ + "')")
    public ApiResponse<List<ShippingLineFreeTimeResponse>> list() {
        return ApiResponse.success(service.list());
    }

    @Operation(summary = "Ajouter un armateur", description = """
            409 DUPLICATE_RESOURCE si la compagnie figure déjà (casse ignorée). Requiert TRANSIT_FREE_TIME_MANAGE.""")
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FREE_TIME_MANAGE + "')")
    public ResponseEntity<ApiResponse<ShippingLineFreeTimeResponse>> create(
            @Valid @RequestBody ShippingLineFreeTimeRequest request) {
        ShippingLineFreeTimeResponse line = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/transit/free-time-grid/" + line.id()))
                .body(ApiResponse.success("Armateur ajouté à la grille", line));
    }

    @Operation(summary = "Modifier un armateur", description = "Version obligatoire. Requiert TRANSIT_FREE_TIME_MANAGE.")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FREE_TIME_MANAGE + "')")
    public ApiResponse<ShippingLineFreeTimeResponse> update(@PathVariable UUID id,
                                                            @Valid @RequestBody ShippingLineFreeTimeRequest request) {
        return ApiResponse.success("Grille modifiée", service.update(id, request));
    }

    @Operation(summary = "Retirer un armateur", description = """
            Les conteneurs déjà saisis gardent leur franchise. Requiert TRANSIT_FREE_TIME_MANAGE.""")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRANSIT_FREE_TIME_MANAGE + "')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
