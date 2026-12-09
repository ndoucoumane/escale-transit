package com.escale.user.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.escale.common.exception.BusinessException;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ForbiddenException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.permission.Permissions;
import com.escale.role.RoleCodes;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.security.AuthenticatedUser;
import com.escale.security.PrivilegeGuard;
import com.escale.user.UserErrorCode;
import com.escale.user.dto.request.AssignRolesRequest;
import com.escale.user.dto.request.CreateUserRequest;
import com.escale.user.dto.request.ResetPasswordRequest;
import com.escale.user.dto.request.UpdateUserRequest;
import com.escale.user.dto.response.UserResponse;
import com.escale.user.entity.User;
import com.escale.user.event.UserAccessRevokedEvent;
import com.escale.user.mapper.UserMapper;
import com.escale.user.repository.UserRepository;
import com.escale.user.specification.UserSearchCriteria;
import com.escale.user.specification.UserSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administration des comptes utilisateurs.
 *
 * <p>Règles de protection des comptes :
 * <ul>
 *   <li>on ne peut ni se désactiver, ni modifier ses propres rôles, ni réinitialiser son propre mot de passe
 *       par la voie administrative (le changement de son mot de passe passe par /auth/change-password) ;</li>
 *   <li>on ne peut administrer (modifier, désactiver, réinitialiser) qu'un utilisateur dont on détient
 *       toutes les permissions, et n'attribuer ou retirer que des rôles dont on détient toutes les permissions ;</li>
 *   <li>la plateforme conserve toujours au moins un administrateur actif ;</li>
 *   <li>désactivation et réinitialisation de mot de passe révoquent immédiatement les sessions ouvertes.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    public static final Set<String> SORTABLE_FIELDS =
            Set.of("email", "firstName", "lastName", "enabled", "lastLoginAt", "createdAt");

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy, ApplicationEventPublisher eventPublisher, Clock clock) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- consultation

    public UserResponse get(UUID id) {
        return toResponse(findUser(id));
    }

    public PageResponse<UserResponse> search(UserSearchCriteria criteria, Pageable pageable) {
        Pageable safePageable = SortableFields.restrict(pageable, SORTABLE_FIELDS);
        Instant now = clock.instant();
        return PageResponse.from(
                userRepository.findAll(UserSpecifications.matching(criteria), safePageable),
                user -> UserMapper.toResponse(user, now));
    }

    // ---------------------------------------------------------------- création / modification

    @Transactional
    public UserResponse create(AuthenticatedUser actor, CreateUserRequest request) {
        String email = EmailNormalizer.normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Un utilisateur avec l'email '%s' existe déjà.".formatted(email));
        }
        passwordPolicy.validate(request.password(), email, "password");
        List<Role> roles = resolveRoles(request.roleCodesOrEmpty());
        if (!roles.isEmpty()) {
            PrivilegeGuard.requireAll(actor, Set.of(Permissions.USER_ASSIGN_ROLES), "Attribution de rôles");
            PrivilegeGuard.requireAll(actor, permissionsOf(roles), "Attribution de rôles");
        }

        Instant now = clock.instant();
        User user = User.create(email, request.firstName().trim(), request.lastName().trim(),
                trimToNull(request.phone()), passwordEncoder.encode(request.password()), now);
        user.replaceRoles(roles, actor.userId(), now);
        userRepository.save(user);
        log.info("Utilisateur {} créé par {} avec les rôles {}", user.getId(), actor.userId(), user.roleCodes());
        return toResponse(user);
    }

    @Transactional
    public UserResponse update(AuthenticatedUser actor, UUID id, UpdateUserRequest request) {
        User user = findUser(id);
        if (!user.getId().equals(actor.userId())) {
            assertCanAdminister(actor, user, "Modification de l'utilisateur");
        }
        String email = EmailNormalizer.normalize(request.email());
        if (userRepository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateResourceException("Un utilisateur avec l'email '%s' existe déjà.".formatted(email));
        }
        user.updateProfile(email, request.firstName().trim(), request.lastName().trim(), trimToNull(request.phone()));
        log.info("Utilisateur {} modifié par {}", id, actor.userId());
        return toResponse(user);
    }

    // ---------------------------------------------------------------- activation

    @Transactional
    public UserResponse disable(AuthenticatedUser actor, UUID id) {
        User user = findUser(id);
        assertNotSelf(actor, user, "Vous ne pouvez pas désactiver votre propre compte.");
        assertCanAdminister(actor, user, "Désactivation de l'utilisateur");
        if (user.isEnabled() && user.hasRole(RoleCodes.ADMIN)) {
            assertAnotherActiveAdminRemains();
        }
        if (user.isEnabled()) {
            user.disable();
            eventPublisher.publishEvent(new UserAccessRevokedEvent(user.getId(), UserAccessRevokedEvent.Cause.USER_DISABLED));
            log.info("Utilisateur {} désactivé par {}", id, actor.userId());
        }
        return toResponse(user);
    }

    /** Réactive le compte et lève un éventuel verrouillage temporaire. */
    @Transactional
    public UserResponse enable(AuthenticatedUser actor, UUID id) {
        User user = findUser(id);
        assertNotSelf(actor, user, "Vous ne pouvez pas réactiver votre propre compte.");
        assertCanAdminister(actor, user, "Activation de l'utilisateur");
        user.enable();
        userRepository.clearLoginLock(user.getId());
        log.info("Utilisateur {} activé par {}", id, actor.userId());
        return toResponse(reload(user));
    }

    // ---------------------------------------------------------------- rôles et identifiants

    @Transactional
    public UserResponse assignRoles(AuthenticatedUser actor, UUID id, AssignRolesRequest request) {
        User user = findUser(id);
        assertNotSelf(actor, user, "Vous ne pouvez pas modifier vos propres rôles.");
        assertCanAdminister(actor, user, "Attribution de rôles");

        List<Role> target = resolveRoles(request.roleCodes());
        Set<Role> current = user.roles();
        Set<Role> changed = Stream.concat(
                        target.stream().filter(role -> !current.contains(role)),
                        current.stream().filter(role -> !target.contains(role)))
                .collect(Collectors.toSet());
        PrivilegeGuard.requireAll(actor, permissionsOf(changed), "Attribution de rôles");

        boolean losesAdmin = user.hasRole(RoleCodes.ADMIN)
                && target.stream().noneMatch(Role::isAdmin);
        if (losesAdmin && user.isEnabled()) {
            assertAnotherActiveAdminRemains();
        }
        user.replaceRoles(target, actor.userId(), clock.instant());
        log.info("Rôles de l'utilisateur {} remplacés par {} : {}", id, actor.userId(), user.roleCodes());
        return toResponse(user);
    }

    @Transactional
    public void resetPassword(AuthenticatedUser actor, UUID id, ResetPasswordRequest request) {
        User user = findUser(id);
        assertNotSelf(actor, user, "Utilisez le changement de mot de passe de votre profil.");
        assertCanAdminister(actor, user, "Réinitialisation du mot de passe");
        passwordPolicy.validate(request.newPassword(), user.getEmail(), "newPassword");

        user.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
        userRepository.clearLoginLock(user.getId());
        eventPublisher.publishEvent(new UserAccessRevokedEvent(user.getId(), UserAccessRevokedEvent.Cause.PASSWORD_RESET));
        log.info("Mot de passe de l'utilisateur {} réinitialisé par {}", id, actor.userId());
    }

    // ---------------------------------------------------------------- règles

    private void assertNotSelf(AuthenticatedUser actor, User target, String message) {
        if (target.getId().equals(actor.userId())) {
            throw new ForbiddenException(UserErrorCode.SELF_MODIFICATION_FORBIDDEN, message);
        }
    }

    /** Anti-élévation : l'acteur doit détenir toutes les permissions de l'utilisateur administré. */
    private void assertCanAdminister(AuthenticatedUser actor, User target, String action) {
        PrivilegeGuard.requireAll(actor, userRepository.findPermissionCodes(target.getId()), action);
    }

    /**
     * Le verrou sur la ligne du rôle ADMIN sérialise les opérations concurrentes qui pourraient,
     * ensemble, désactiver ou rétrograder tous les administrateurs.
     */
    private void assertAnotherActiveAdminRemains() {
        roleRepository.lockByCode(RoleCodes.ADMIN);
        if (userRepository.countEnabledWithRole(RoleCodes.ADMIN) <= 1) {
            throw new BusinessException(UserErrorCode.LAST_ACTIVE_ADMIN,
                    "Opération impossible : la plateforme doit conserver au moins un administrateur actif.");
        }
    }

    private List<Role> resolveRoles(Collection<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        List<Role> roles = roleRepository.findByCodeIn(codes);
        if (roles.size() != new HashSet<>(codes).size()) {
            Set<String> unknown = new TreeSet<>(codes);
            roles.forEach(role -> unknown.remove(role.getCode()));
            throw ValidationException.ofField("roleCodes", "Rôle(s) inconnu(s) : " + String.join(", ", unknown));
        }
        return roles;
    }

    private static Set<String> permissionsOf(Collection<Role> roles) {
        return roles.stream().flatMap(role -> role.permissionCodes().stream()).collect(Collectors.toSet());
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Utilisateur", id));
    }

    /** Relit l'entité après une mise à jour par requête (le contexte de persistance a été vidé). */
    private User reload(User user) {
        return findUser(user.getId());
    }

    private UserResponse toResponse(User user) {
        return UserMapper.toResponse(user, clock.instant());
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
