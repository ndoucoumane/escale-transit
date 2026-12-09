package com.escale.role.service;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.permission.entity.Permission;
import com.escale.permission.service.PermissionService;
import com.escale.role.RoleErrorCode;
import com.escale.role.dto.request.CreateRoleRequest;
import com.escale.role.dto.request.ReplaceRolePermissionsRequest;
import com.escale.role.dto.request.UpdateRoleRequest;
import com.escale.role.dto.response.RoleResponse;
import com.escale.role.entity.Role;
import com.escale.role.mapper.RoleMapper;
import com.escale.role.repository.RoleRepository;
import com.escale.security.AuthenticatedUser;
import com.escale.security.PrivilegeGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestion des rôles. Règles :
 * <ul>
 *   <li>le code d'un rôle est unique et immuable ;</li>
 *   <li>les permissions du rôle ADMIN ne sont pas modifiables (il les détient toutes) ;</li>
 *   <li>un rôle système ou attribué à au moins un utilisateur ne peut pas être supprimé ;</li>
 *   <li>on ne peut ajouter ou retirer à un rôle que des permissions que l'on détient soi-même.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class RoleService {

    private static final Logger log = LoggerFactory.getLogger(RoleService.class);

    private final RoleRepository roleRepository;
    private final PermissionService permissionService;
    private final Clock clock;

    public RoleService(RoleRepository roleRepository, PermissionService permissionService, Clock clock) {
        this.roleRepository = roleRepository;
        this.permissionService = permissionService;
        this.clock = clock;
    }

    public List<RoleResponse> listAll() {
        return roleRepository.findAllByOrderByNameAsc().stream().map(RoleMapper::toResponse).toList();
    }

    public RoleResponse get(UUID id) {
        return RoleMapper.toResponse(findRole(id));
    }

    @Transactional
    public RoleResponse create(AuthenticatedUser actor, CreateRoleRequest request) {
        if (roleRepository.existsByCode(request.code())) {
            throw new DuplicateResourceException("Un rôle avec le code '%s' existe déjà.".formatted(request.code()));
        }
        Set<Permission> permissions = permissionService.resolve(request.permissionCodes(), "permissionCodes");
        PrivilegeGuard.requireAll(actor, request.permissionCodes(), "Création du rôle");

        Role role = Role.create(request.code(), request.name().trim(), trimToNull(request.description()));
        role.replacePermissions(permissions, actor.userId(), clock.instant());
        roleRepository.save(role);
        log.info("Rôle {} créé par {} avec les permissions {}", role.getCode(), actor.userId(), request.permissionCodes());
        return RoleMapper.toResponse(role);
    }

    @Transactional
    public RoleResponse update(AuthenticatedUser actor, UUID id, UpdateRoleRequest request) {
        Role role = findRole(id);
        role.rename(request.name().trim(), trimToNull(request.description()));
        log.info("Rôle {} modifié par {}", role.getCode(), actor.userId());
        return RoleMapper.toResponse(role);
    }

    @Transactional
    public RoleResponse replacePermissions(AuthenticatedUser actor, UUID id, ReplaceRolePermissionsRequest request) {
        Role role = findRole(id);
        if (role.isAdmin()) {
            throw new BusinessException(RoleErrorCode.SYSTEM_ROLE_PROTECTED,
                    "Les permissions du rôle ADMIN ne sont pas modifiables : il les détient toutes.");
        }
        Set<Permission> target = permissionService.resolve(request.permissionCodes(), "permissionCodes");
        PrivilegeGuard.requireAll(actor, changedCodes(role.permissionCodes(), request.permissionCodes()),
                "Modification des permissions du rôle");

        role.replacePermissions(target, actor.userId(), clock.instant());
        log.info("Permissions du rôle {} remplacées par {} : {}", role.getCode(), actor.userId(), request.permissionCodes());
        return RoleMapper.toResponse(role);
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        Role role = findRole(id);
        if (role.isSystemRole()) {
            throw new BusinessException(RoleErrorCode.SYSTEM_ROLE_PROTECTED,
                    "Le rôle système '%s' ne peut pas être supprimé.".formatted(role.getCode()));
        }
        if (roleRepository.isAssignedToAnyUser(role.getId())) {
            throw new BusinessException(RoleErrorCode.ROLE_IN_USE,
                    "Le rôle '%s' est attribué à des utilisateurs : retirez-le avant de le supprimer.".formatted(role.getCode()));
        }
        PrivilegeGuard.requireAll(actor, role.permissionCodes(), "Suppression du rôle");
        roleRepository.delete(role);
        log.info("Rôle {} supprimé par {}", role.getCode(), actor.userId());
    }

    private Role findRole(UUID id) {
        return roleRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Rôle", id));
    }

    /** Permissions ajoutées ou retirées : celles que l'acteur doit détenir. */
    private static Set<String> changedCodes(Collection<String> current, Collection<String> target) {
        Set<String> added = new HashSet<>(target);
        added.removeAll(current);
        Set<String> removed = new HashSet<>(current);
        removed.removeAll(target);
        return Stream.concat(added.stream(), removed.stream()).collect(Collectors.toSet());
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
