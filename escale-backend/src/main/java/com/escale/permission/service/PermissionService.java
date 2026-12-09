package com.escale.permission.service;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.escale.common.exception.ValidationException;
import com.escale.permission.dto.PermissionResponse;
import com.escale.permission.entity.Permission;
import com.escale.permission.repository.PermissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PermissionService {

    private final PermissionRepository permissionRepository;

    public PermissionService(PermissionRepository permissionRepository) {
        this.permissionRepository = permissionRepository;
    }

    public List<PermissionResponse> listAll() {
        return permissionRepository.findAllByOrderByModuleAscCodeAsc().stream()
                .map(PermissionResponse::from)
                .toList();
    }

    /**
     * Résout des codes de permission ; tout code inconnu est une erreur de validation
     * (on ne crée jamais de permission à la volée).
     */
    public Set<Permission> resolve(Collection<String> codes, String field) {
        Set<Permission> permissions = Set.copyOf(permissionRepository.findByCodeIn(codes));
        if (permissions.size() != Set.copyOf(codes).size()) {
            Set<String> known = permissions.stream().map(Permission::getCode).collect(Collectors.toSet());
            Set<String> unknown = new TreeSet<>(codes);
            unknown.removeAll(known);
            throw ValidationException.ofField(field, "Permission(s) inconnue(s) : " + String.join(", ", unknown));
        }
        return permissions;
    }
}
