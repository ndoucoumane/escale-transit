package com.escale.role.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.role.dto.request.CreateRoleRequest;
import com.escale.role.dto.request.ReplaceRolePermissionsRequest;
import com.escale.role.dto.request.UpdateRoleRequest;
import com.escale.role.dto.response.RoleResponse;
import com.escale.role.service.RoleService;
import com.escale.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Rôles", description = "Rôles et attribution des permissions")
@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @Operation(summary = "Lister les rôles", description = "Référentiel de taille bornée, non paginé. Requiert ROLE_READ.")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_READ + "')")
    public ApiResponse<List<RoleResponse>> list() {
        return ApiResponse.success(roleService.listAll());
    }

    @Operation(summary = "Consulter un rôle", description = "Requiert ROLE_READ.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_READ + "')")
    public ApiResponse<RoleResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(roleService.get(id));
    }

    @Operation(summary = "Créer un rôle",
            description = "Requiert ROLE_MANAGE. On ne peut attribuer au rôle que des permissions que l'on détient (403 INSUFFICIENT_PRIVILEGES).")
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_MANAGE + "')")
    public ResponseEntity<ApiResponse<RoleResponse>> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                            @Valid @RequestBody CreateRoleRequest request) {
        RoleResponse role = roleService.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/roles/" + role.id()))
                .body(ApiResponse.success("Rôle créé avec succès", role));
    }

    @Operation(summary = "Modifier le libellé d'un rôle", description = "Requiert ROLE_MANAGE. Le code est immuable.")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_MANAGE + "')")
    public ApiResponse<RoleResponse> update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                            @PathVariable UUID id, @Valid @RequestBody UpdateRoleRequest request) {
        return ApiResponse.success("Rôle modifié avec succès", roleService.update(actor, id, request));
    }

    @Operation(summary = "Remplacer les permissions d'un rôle",
            description = "Requiert ROLE_MANAGE. Interdit sur ADMIN (409 SYSTEM_ROLE_PROTECTED). Les permissions ajoutées ou retirées doivent être détenues par l'appelant.")
    @PutMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_MANAGE + "')")
    public ApiResponse<RoleResponse> replacePermissions(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                        @PathVariable UUID id,
                                                        @Valid @RequestBody ReplaceRolePermissionsRequest request) {
        return ApiResponse.success("Permissions mises à jour", roleService.replacePermissions(actor, id, request));
    }

    @Operation(summary = "Supprimer un rôle",
            description = "Requiert ROLE_MANAGE. Refusé pour un rôle système ou attribué à des utilisateurs (409).")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_MANAGE + "')")
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                       @PathVariable UUID id) {
        roleService.delete(actor, id);
        return ResponseEntity.noContent().build();
    }
}
