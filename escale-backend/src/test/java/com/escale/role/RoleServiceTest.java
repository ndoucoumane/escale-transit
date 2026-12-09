package com.escale.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.permission.Permissions;
import com.escale.permission.service.PermissionService;
import com.escale.role.dto.request.CreateRoleRequest;
import com.escale.role.dto.request.ReplaceRolePermissionsRequest;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.role.service.RoleService;
import com.escale.security.AuthenticatedUser;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RoleServiceTest {

    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final RoleService service = new RoleService(roleRepository, permissionService, new MutableClock(TestEntities.NOW));
    private AuthenticatedUser roleManager;

    @BeforeEach
    void setUp() {
        roleManager = TestEntities.principal(TestEntities.user("rm@escale.test"),
                Permissions.ROLE_READ, Permissions.ROLE_MANAGE, Permissions.USER_READ);
        when(permissionService.resolve(anyCollection(), anyString())).thenAnswer(invocation -> {
            Collection<String> codes = invocation.getArgument(0);
            return codes.stream().map(TestEntities::permission).collect(Collectors.toSet());
        });
    }

    @Test
    void createsRoleWithHeldPermissions() {
        var response = service.create(roleManager,
                new CreateRoleRequest("AUDITOR", " Auditeur ", " ", Set.of(Permissions.USER_READ)));

        assertThat(response.code()).isEqualTo("AUDITOR");
        assertThat(response.name()).isEqualTo("Auditeur");
        assertThat(response.description()).isNull();
        assertThat(response.systemRole()).isFalse();
        verify(roleRepository).save(any(Role.class));
    }

    @Test
    void rejectsDuplicateCode() {
        when(roleRepository.existsByCode("AUDITOR")).thenReturn(true);

        assertThatThrownBy(() -> service.create(roleManager, new CreateRoleRequest("AUDITOR", "A", null, Set.of())))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void cannotGrantPermissionsNotHeld() {
        assertThatThrownBy(() -> service.create(roleManager,
                new CreateRoleRequest("SNEAKY", "S", null, Set.of(Permissions.USER_RESET_PASSWORD))))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
        verify(roleRepository, never()).save(any());
    }

    @Test
    void cannotRemovePermissionsNotHeld() {
        Role role = TestEntities.role("CUSTOM", false, Permissions.USER_RESET_PASSWORD, Permissions.USER_READ);
        when(roleRepository.findById(role.getId())).thenReturn(Optional.of(role));

        assertThatThrownBy(() -> service.replacePermissions(roleManager, role.getId(),
                new ReplaceRolePermissionsRequest(Set.of(Permissions.USER_READ))))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
    }

    @Test
    void adminPermissionsAreLocked() {
        Role admin = TestEntities.role("ADMIN", true, Permissions.ROLE_MANAGE);
        when(roleRepository.findById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.replacePermissions(roleManager, admin.getId(),
                new ReplaceRolePermissionsRequest(Set.of())))
                .extracting("errorCode").isEqualTo(RoleErrorCode.SYSTEM_ROLE_PROTECTED);
    }

    @Test
    void systemOrAssignedRolesCannotBeDeleted() {
        Role system = TestEntities.role("TRANSIT_AGENT", true);
        Role assigned = TestEntities.role("CUSTOM", false);
        when(roleRepository.findById(system.getId())).thenReturn(Optional.of(system));
        when(roleRepository.findById(assigned.getId())).thenReturn(Optional.of(assigned));
        when(roleRepository.isAssignedToAnyUser(assigned.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.delete(roleManager, system.getId()))
                .extracting("errorCode").isEqualTo(RoleErrorCode.SYSTEM_ROLE_PROTECTED);
        assertThatThrownBy(() -> service.delete(roleManager, assigned.getId()))
                .extracting("errorCode").isEqualTo(RoleErrorCode.ROLE_IN_USE);
        verify(roleRepository, never()).delete(any());
    }
}
