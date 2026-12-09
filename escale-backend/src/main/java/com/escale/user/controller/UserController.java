package com.escale.user.controller;

import java.net.URI;
import java.util.UUID;

import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import com.escale.security.AuthenticatedUser;
import com.escale.user.dto.request.AssignRolesRequest;
import com.escale.user.dto.request.CreateUserRequest;
import com.escale.user.dto.request.ResetPasswordRequest;
import com.escale.user.dto.request.UpdateUserRequest;
import com.escale.user.dto.response.UserResponse;
import com.escale.user.service.UserService;
import com.escale.user.specification.UserSearchCriteria;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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

@Tag(name = "Utilisateurs", description = "Administration des comptes utilisateurs")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Rechercher des utilisateurs",
            description = "Liste paginée. Tri autorisé sur : email, firstName, lastName, enabled, lastLoginAt, createdAt. Requiert USER_READ.")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")
    public ApiResponse<PageResponse<UserResponse>> search(
            @Parameter(description = "Texte recherché dans l'email, le prénom et le nom") @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String roleCode,
            @ParameterObject @PageableDefault(size = 20, sort = "lastName") Pageable pageable) {
        return ApiResponse.success(userService.search(new UserSearchCriteria(query, enabled, roleCode), pageable));
    }

    @Operation(summary = "Consulter un utilisateur", description = "Requiert USER_READ.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")
    public ApiResponse<UserResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(userService.get(id));
    }

    @Operation(summary = "Créer un utilisateur",
            description = "Requiert USER_CREATE, et USER_ASSIGN_ROLES si des rôles sont fournis. 409 si l'email existe déjà.")
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.USER_CREATE + "')")
    public ResponseEntity<ApiResponse<UserResponse>> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                            @Valid @RequestBody CreateUserRequest request) {
        UserResponse user = userService.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + user.id()))
                .body(ApiResponse.success("Utilisateur créé avec succès", user));
    }

    @Operation(summary = "Modifier les informations d'un utilisateur", description = "Requiert USER_UPDATE.")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_UPDATE + "')")
    public ApiResponse<UserResponse> update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                            @PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.success("Utilisateur modifié avec succès", userService.update(actor, id, request));
    }

    @Operation(summary = "Désactiver un utilisateur",
            description = "Requiert USER_ACTIVATION. Révoque immédiatement ses sessions. Interdit sur soi-même (403) et sur le dernier administrateur actif (409).")
    @PatchMapping("/{id}/disable")
    @PreAuthorize("hasAuthority('" + Permissions.USER_ACTIVATION + "')")
    public ApiResponse<UserResponse> disable(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                             @PathVariable UUID id) {
        return ApiResponse.success("Utilisateur désactivé", userService.disable(actor, id));
    }

    @Operation(summary = "Activer un utilisateur",
            description = "Requiert USER_ACTIVATION. Lève également un verrouillage temporaire dû aux échecs de connexion.")
    @PatchMapping("/{id}/enable")
    @PreAuthorize("hasAuthority('" + Permissions.USER_ACTIVATION + "')")
    public ApiResponse<UserResponse> enable(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                            @PathVariable UUID id) {
        return ApiResponse.success("Utilisateur activé", userService.enable(actor, id));
    }

    @Operation(summary = "Remplacer les rôles d'un utilisateur",
            description = "Requiert USER_ASSIGN_ROLES. Interdit sur soi-même. Les rôles ajoutés ou retirés doivent être couverts par les permissions de l'appelant.")
    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('" + Permissions.USER_ASSIGN_ROLES + "')")
    public ApiResponse<UserResponse> assignRoles(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                                 @PathVariable UUID id, @Valid @RequestBody AssignRolesRequest request) {
        return ApiResponse.success("Rôles mis à jour", userService.assignRoles(actor, id, request));
    }

    @Operation(summary = "Réinitialiser le mot de passe d'un utilisateur",
            description = "Requiert USER_RESET_PASSWORD. Révoque toutes les sessions de l'utilisateur et lève son verrouillage.")
    @PutMapping("/{id}/password")
    @PreAuthorize("hasAuthority('" + Permissions.USER_RESET_PASSWORD + "')")
    public ApiResponse<Void> resetPassword(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
                                           @PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(actor, id, request);
        return ApiResponse.message("Mot de passe réinitialisé");
    }
}
