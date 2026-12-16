package com.escale.support;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.escale.client.entity.Client;
import com.escale.client.enums.ClientType;
import com.escale.client.repository.ClientRepository;
import com.escale.permission.repository.PermissionRepository;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Création directe de données de test (sans passer par l'API) et remise à zéro de la base. */
@Component
public class TestDataFactory {

    public static final String DEFAULT_PASSWORD = "Escale-Test-2026!";

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public TestDataFactory(UserRepository userRepository, ClientRepository clientRepository, RoleRepository roleRepository,
                           PermissionRepository permissionRepository, PasswordEncoder passwordEncoder,
                           TransactionTemplate transactionTemplate, JdbcTemplate jdbcTemplate, Clock clock) {
        this.userRepository = userRepository;
        this.clientRepository = clientRepository;
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    /** Supprime utilisateurs, sessions et rôles personnalisés ; conserve le référentiel issu des migrations. */
    public void resetDatabase() {
        jdbcTemplate.batchUpdate(
                "DELETE FROM shipping_line_free_time",
                "DELETE FROM dossier_assignment",
                "DELETE FROM dossier_container",
                "DELETE FROM container",
                "DELETE FROM document_attachment_content",
                "DELETE FROM document_attachment",
                "DELETE FROM bad_return",
                "DELETE FROM dossier_fee",
                "DELETE FROM bill_of_lading",
                "DELETE FROM air_waybill",
                "DELETE FROM customs_declaration",
                "DELETE FROM dossier_status_history",
                "DELETE FROM transit_dossier",
                "DELETE FROM dossier_number_counter",
                "DELETE FROM client_contact",
                "DELETE FROM client",
                "ALTER SEQUENCE client_code_seq RESTART",
                "DELETE FROM refresh_token",
                "DELETE FROM auth_session",
                "DELETE FROM user_role",
                "DELETE FROM role WHERE NOT system_role",
                "UPDATE role SET created_by = NULL, updated_by = NULL",
                "UPDATE role_permission SET granted_by = NULL",
                "UPDATE app_user SET created_by = NULL, updated_by = NULL",
                "DELETE FROM app_user");
    }

    public User user(String email, String... roleCodes) {
        return transactionTemplate.execute(status -> {
            User user = User.create(email, "Prénom", "Nom " + email.substring(0, email.indexOf('@')), null,
                    passwordEncoder.encode(DEFAULT_PASSWORD), clock.instant());
            user.replaceRoles(roleRepository.findByCodeIn(List.of(roleCodes)), null, clock.instant());
            return userRepository.save(user);
        });
    }

    public Role customRole(String code, String... permissionCodes) {
        return transactionTemplate.execute(status -> {
            Role role = Role.create(code, "Rôle " + code, null);
            role.replacePermissions(permissionRepository.findByCodeIn(Set.of(permissionCodes)), null, clock.instant());
            return roleRepository.save(role);
        });
    }

    /** Rôle détenant toutes les permissions existantes, quelles que soient celles ajoutées par les lots suivants. */
    public Role customRoleWithAllPermissions(String code) {
        return transactionTemplate.execute(status -> {
            Role role = Role.create(code, "Rôle " + code, null);
            role.replacePermissions(permissionRepository.findAll(), null, clock.instant());
            return roleRepository.save(role);
        });
    }

    public Client client(String companyName) {
        return transactionTemplate.execute(status -> clientRepository.save(Client.create(
                "CLI-%05d".formatted(clientRepository.nextCodeNumber()),
                new Client.ClientDetails(companyName, ClientType.COMPANY, null, null, null, null, null, "Dakar", "SN", null))));
    }

    public void deactivateClient(UUID clientId) {
        transactionTemplate.executeWithoutResult(status -> clientRepository.findById(clientId).orElseThrow().deactivate());
    }

    public void disable(UUID userId) {
        transactionTemplate.executeWithoutResult(status -> userRepository.findById(userId).orElseThrow().disable());
    }
}
