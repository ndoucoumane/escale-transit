package com.escale.permission.dto;

import com.escale.permission.entity.Permission;

public record PermissionResponse(String code, String module, String description) {

    public static PermissionResponse from(Permission permission) {
        return new PermissionResponse(permission.getCode(), permission.getModule(), permission.getDescription());
    }
}
