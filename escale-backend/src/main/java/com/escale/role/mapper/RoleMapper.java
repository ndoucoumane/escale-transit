package com.escale.role.mapper;

import java.util.Comparator;

import com.escale.permission.dto.PermissionResponse;
import com.escale.role.dto.response.RoleResponse;
import com.escale.role.dto.response.RoleSummaryResponse;
import com.escale.role.entity.Role;
import com.escale.role.entity.RolePermission;

public final class RoleMapper {

    private RoleMapper() {
    }

    public static RoleResponse toResponse(Role role) {
        return new RoleResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.isSystemRole(),
                role.getPermissions().stream()
                        .map(RolePermission::getPermission)
                        .map(PermissionResponse::from)
                        .sorted(Comparator.comparing(PermissionResponse::module).thenComparing(PermissionResponse::code))
                        .toList(),
                role.getCreatedAt(),
                role.getUpdatedAt());
    }

    public static RoleSummaryResponse toSummary(Role role) {
        return new RoleSummaryResponse(role.getCode(), role.getName());
    }
}
