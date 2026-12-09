package com.escale.role.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.escale.permission.dto.PermissionResponse;

public record RoleResponse(
        UUID id,
        String code,
        String name,
        String description,
        boolean systemRole,
        List<PermissionResponse> permissions,
        Instant createdAt,
        Instant updatedAt) {
}
