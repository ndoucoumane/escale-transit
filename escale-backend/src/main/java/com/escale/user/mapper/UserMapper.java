package com.escale.user.mapper;

import java.time.Instant;
import java.util.Comparator;

import com.escale.role.dto.response.RoleSummaryResponse;
import com.escale.role.mapper.RoleMapper;
import com.escale.user.dto.response.UserResponse;
import com.escale.user.dto.response.UserSummaryResponse;
import com.escale.user.entity.User;
import com.escale.user.entity.UserRole;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserSummaryResponse toSummary(User user) {
        return user == null ? null
                : new UserSummaryResponse(user.getId(), user.getFirstName() + " " + user.getLastName(), user.getEmail());
    }

    public static UserResponse toResponse(User user, Instant now) {
        boolean locked = user.isLocked(now);
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.isEnabled(),
                locked,
                locked ? user.getLockedUntil() : null,
                user.getLastLoginAt(),
                user.getPasswordChangedAt(),
                user.getUserRoles().stream()
                        .map(UserRole::getRole)
                        .map(RoleMapper::toSummary)
                        .sorted(Comparator.comparing(RoleSummaryResponse::code))
                        .toList(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
