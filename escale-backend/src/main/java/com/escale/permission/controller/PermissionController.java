package com.escale.permission.controller;

import java.util.List;

import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.permission.dto.PermissionResponse;
import com.escale.permission.service.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Permissions", description = "Catalogue des permissions (lecture seule, défini par les migrations)")
@RestController
@RequestMapping("/api/v1/permissions")
public class PermissionController {

    private final PermissionService permissionService;

    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Operation(summary = "Lister les permissions",
            description = "Référentiel de taille bornée (quelques dizaines d'entrées), renvoyé sans pagination. Requiert ROLE_READ.")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_READ + "')")
    public ApiResponse<List<PermissionResponse>> list() {
        return ApiResponse.success(permissionService.listAll());
    }
}
