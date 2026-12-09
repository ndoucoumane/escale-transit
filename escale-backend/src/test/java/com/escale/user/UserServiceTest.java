package com.escale.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.permission.Permissions;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.security.AuthenticatedUser;
import com.escale.security.SecurityProperties;
import com.escale.support.MutableClock;
import com.escale.support.TestEntities;
import com.escale.user.dto.request.AssignRolesRequest;
import com.escale.user.dto.request.CreateUserRequest;
import com.escale.user.dto.request.ResetPasswordRequest;
import com.escale.user.entity.User;
import com.escale.user.event.UserAccessRevokedEvent;
import com.escale.user.repository.UserRepository;
import com.escale.user.service.PasswordPolicy;
import com.escale.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserServiceTest {

    private static final String[] ALL_IDENTITY_PERMISSIONS = {
            Permissions.USER_READ, Permissions.USER_CREATE, Permissions.USER_UPDATE, Permissions.USER_ACTIVATION,
            Permissions.USER_RESET_PASSWORD, Permissions.USER_ASSIGN_ROLES, Permissions.ROLE_READ, Permissions.ROLE_MANAGE};
    private static final String VALID_PASSWORD = "Mot-De-Passe-Solide-1";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private UserService service;

    private final Role adminRole = TestEntities.role("ADMIN", true, ALL_IDENTITY_PERMISSIONS);
    private final Role agentRole = TestEntities.role("TRANSIT_AGENT", true);
    private User admin;
    private AuthenticatedUser adminPrincipal;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties(
                new SecurityProperties.Jwt("x".repeat(40), "escale", Duration.ofMinutes(15)),
                new SecurityProperties.RefreshToken(Duration.ofDays(7), Duration.ofSeconds(10), "c", "/", true),
                new SecurityProperties.Login(5, Duration.ofMinutes(15)),
                new SecurityProperties.Password(12, 4));
        service = new UserService(userRepository, roleRepository, passwordEncoder, new PasswordPolicy(properties),
                eventPublisher, new MutableClock(TestEntities.NOW));
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}encoded");
        admin = TestEntities.user("admin@escale.test", adminRole);
        adminPrincipal = TestEntities.principal(admin, ALL_IDENTITY_PERMISSIONS);
    }

    // ---------------------------------------------------------------- création

    @Test
    void createNormalizesEmailHashesPasswordAndAssignsRoles() {
        when(roleRepository.findByCodeIn(anyCollection())).thenReturn(List.of(agentRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(adminPrincipal, new CreateUserRequest(" Awa@Escale.TEST", " Awa ", "Diop",
                null, VALID_PASSWORD, Set.of("TRANSIT_AGENT")));

        assertThat(response.email()).isEqualTo("awa@escale.test");
        assertThat(response.firstName()).isEqualTo("Awa");
        assertThat(response.roles()).extracting("code").containsExactly("TRANSIT_AGENT");
        verify(passwordEncoder).encode(VALID_PASSWORD);
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("awa@escale.test")).thenReturn(true);

        assertThatThrownBy(() -> service.create(adminPrincipal,
                new CreateUserRequest("AWA@escale.test", "Awa", "Diop", null, VALID_PASSWORD, null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createRejectsUnknownRoles() {
        when(roleRepository.findByCodeIn(anyCollection())).thenReturn(List.of(agentRole));

        assertThatThrownBy(() -> service.create(adminPrincipal, new CreateUserRequest("awa@escale.test", "Awa", "Diop",
                null, VALID_PASSWORD, Set.of("TRANSIT_AGENT", "FANTOME"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("FANTOME");
    }

    @Test
    void createWithRolesRequiresAssignRolesPermission() {
        when(roleRepository.findByCodeIn(anyCollection())).thenReturn(List.of(agentRole));
        AuthenticatedUser creatorOnly = TestEntities.principal(admin, Permissions.USER_CREATE);

        assertThatThrownBy(() -> service.create(creatorOnly, new CreateUserRequest("awa@escale.test", "Awa", "Diop",
                null, VALID_PASSWORD, Set.of("TRANSIT_AGENT"))))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
    }

    @Test
    void createCannotGrantRoleBeyondOwnPermissions() {
        when(roleRepository.findByCodeIn(anyCollection())).thenReturn(List.of(adminRole));
        AuthenticatedUser hr = TestEntities.principal(admin, Permissions.USER_CREATE, Permissions.USER_ASSIGN_ROLES);

        assertThatThrownBy(() -> service.create(hr, new CreateUserRequest("awa@escale.test", "Awa", "Diop",
                null, VALID_PASSWORD, Set.of("ADMIN"))))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
    }

    @Test
    void createRejectsWeakPassword() {
        assertThatThrownBy(() -> service.create(adminPrincipal,
                new CreateUserRequest("awa@escale.test", "Awa", "Diop", null, "court", null)))
                .isInstanceOf(ValidationException.class);
    }

    // ---------------------------------------------------------------- désactivation

    @Test
    void disablingPublishesAccessRevocation() {
        User agent = TestEntities.user("agent@escale.test", agentRole);
        when(userRepository.findById(agent.getId())).thenReturn(Optional.of(agent));
        when(userRepository.findPermissionCodes(agent.getId())).thenReturn(Set.of());

        var response = service.disable(adminPrincipal, agent.getId());

        assertThat(response.enabled()).isFalse();
        verify(eventPublisher).publishEvent(new UserAccessRevokedEvent(agent.getId(), UserAccessRevokedEvent.Cause.USER_DISABLED));
    }

    @Test
    void cannotDisableSelf() {
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.disable(adminPrincipal, admin.getId()))
                .extracting("errorCode").isEqualTo(UserErrorCode.SELF_MODIFICATION_FORBIDDEN);
    }

    @Test
    void cannotDisableLastActiveAdmin() {
        User otherAdmin = TestEntities.user("admin2@escale.test", adminRole);
        when(userRepository.findById(otherAdmin.getId())).thenReturn(Optional.of(otherAdmin));
        when(userRepository.findPermissionCodes(otherAdmin.getId())).thenReturn(Set.of(ALL_IDENTITY_PERMISSIONS));
        when(userRepository.countEnabledWithRole("ADMIN")).thenReturn(1L);

        assertThatThrownBy(() -> service.disable(adminPrincipal, otherAdmin.getId()))
                .extracting("errorCode").isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN);
        verify(roleRepository).lockByCode("ADMIN");
        assertThat(otherAdmin.isEnabled()).isTrue();
    }

    @Test
    void cannotAdministerMorePrivilegedUser() {
        User otherAdmin = TestEntities.user("admin2@escale.test", adminRole);
        when(userRepository.findById(otherAdmin.getId())).thenReturn(Optional.of(otherAdmin));
        when(userRepository.findPermissionCodes(otherAdmin.getId())).thenReturn(Set.of(ALL_IDENTITY_PERMISSIONS));
        AuthenticatedUser hr = TestEntities.principal(admin, Permissions.USER_ACTIVATION, Permissions.USER_RESET_PASSWORD);

        assertThatThrownBy(() -> service.disable(hr, otherAdmin.getId()))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
        assertThatThrownBy(() -> service.resetPassword(hr, otherAdmin.getId(), new ResetPasswordRequest(VALID_PASSWORD)))
                .extracting("errorCode").isEqualTo(CommonErrorCode.INSUFFICIENT_PRIVILEGES);
    }

    // ---------------------------------------------------------------- rôles

    @Test
    void cannotChangeOwnRoles() {
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.assignRoles(adminPrincipal, admin.getId(), new AssignRolesRequest(Set.of())))
                .extracting("errorCode").isEqualTo(UserErrorCode.SELF_MODIFICATION_FORBIDDEN);
    }

    @Test
    void assignRolesReplacesSet() {
        User agent = TestEntities.user("agent@escale.test", agentRole);
        Role keeper = TestEntities.role("WAREHOUSE_KEEPER", true);
        when(userRepository.findById(agent.getId())).thenReturn(Optional.of(agent));
        when(roleRepository.findByCodeIn(anyCollection())).thenReturn(List.of(keeper));

        var response = service.assignRoles(adminPrincipal, agent.getId(), new AssignRolesRequest(Set.of("WAREHOUSE_KEEPER")));

        assertThat(response.roles()).extracting("code").containsExactly("WAREHOUSE_KEEPER");
    }

    // ---------------------------------------------------------------- mot de passe / divers

    @Test
    void resetPasswordRevokesSessions() {
        User agent = TestEntities.user("agent@escale.test", agentRole);
        when(userRepository.findById(agent.getId())).thenReturn(Optional.of(agent));

        service.resetPassword(adminPrincipal, agent.getId(), new ResetPasswordRequest(VALID_PASSWORD));

        assertThat(agent.getPasswordHash()).isEqualTo("{bcrypt}encoded");
        verify(userRepository).clearLoginLock(agent.getId());
        verify(eventPublisher).publishEvent(new UserAccessRevokedEvent(agent.getId(), UserAccessRevokedEvent.Cause.PASSWORD_RESET));
    }

    @Test
    void unknownUserIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(userRepository.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(unknown)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.disable(adminPrincipal, unknown)).isInstanceOf(ResourceNotFoundException.class);
    }
}
