package com.escale.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.escale.permission.Permissions;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.beans.factory.annotation.Autowired;
import com.escale.support.AbstractIntegrationTest;
import com.escale.support.AuthTestClient.Tokens;
import com.escale.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class UserManagementIntegrationTest extends AbstractIntegrationTest {

    private static final String VALID_PASSWORD = "Mot-De-Passe-Solide-1";

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    // ---------------------------------------------------------------- contrôle d'accès

    @Test
    void readingUsersRequiresUserReadPermission() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        data.user("agent@escale.test", "TRANSIT_AGENT");

        mockMvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(get("/api/v1/users"), "agent@escale.test"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        mockMvc.perform(as(get("/api/v1/users"), "manager@escale.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].roles").isArray())
                .andExpect(content().string(not(containsString("passwordHash"))));
    }

    @Test
    void authenticatedUserWithoutPermissionCannotPerformAdministration() throws Exception {
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        User agent = data.user("agent@escale.test", "TRANSIT_AGENT");

        mockMvc.perform(as(post("/api/v1/users"), "manager@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(newUser("new@escale.test", List.of()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(patch("/api/v1/users/{id}/disable", agent.getId()), "manager@escale.test"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/v1/roles"), "manager@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("code", "X_ROLE", "name", "X", "permissionCodes", List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void sensitiveActuatorEndpointsStayHiddenEvenForAdmins() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        mockMvc.perform(as(get("/actuator/env"), "admin@escale.test")).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- création / consultation

    @Test
    void adminCreatesUserWithRoles() throws Exception {
        data.user("admin@escale.test", "ADMIN");

        mockMvc.perform(as(post("/api/v1/users"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(newUser("Awa.Diop@Escale.TEST", List.of("TRANSIT_AGENT")))))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/api/v1/users/")))
                .andExpect(jsonPath("$.message").value("Utilisateur créé avec succès"))
                .andExpect(jsonPath("$.data.email").value("awa.diop@escale.test"))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.roles[0].code").value("TRANSIT_AGENT"))
                .andExpect(jsonPath("$.data.createdAt").exists());

        auth.login(mockMvc, "awa.diop@escale.test", VALID_PASSWORD);
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        data.user("agent@escale.test", "TRANSIT_AGENT");

        mockMvc.perform(as(post("/api/v1/users"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(newUser("AGENT@escale.test", List.of()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void invalidCreationPayloadsReturn400() throws Exception {
        data.user("admin@escale.test", "ADMIN");

        mockMvc.perform(as(post("/api/v1/users"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", "pas-un-email", "firstName", "", "lastName", "Diop",
                                "password", VALID_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value("doit être une adresse électronique syntaxiquement correcte"))
                .andExpect(jsonPath("$.errors[1].field").value("firstName"));

        mockMvc.perform(as(post("/api/v1/users"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", "weak@escale.test", "firstName", "A", "lastName", "B",
                                "password", "court"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));

        mockMvc.perform(as(post("/api/v1/users"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(newUser("x@escale.test", List.of("ROLE_INEXISTANT")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("roleCodes"));
    }

    @Test
    void unknownUserReturns404() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        mockMvc.perform(as(get("/api/v1/users/{id}", UUID.randomUUID()), "admin@escale.test"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void searchFiltersPaginatesAndRestrictsSorting() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        data.user("awa@escale.test", "TRANSIT_AGENT");
        data.user("moussa@escale.test", "TRANSIT_AGENT");
        data.user("fatou@escale.test", "ACCOUNTANT");

        mockMvc.perform(as(get("/api/v1/users").param("roleCode", "TRANSIT_AGENT").param("size", "1")
                        .param("sort", "email,desc"), "admin@escale.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content[0].email").value("moussa@escale.test"))
                .andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(false));

        mockMvc.perform(as(get("/api/v1/users").param("q", "FAT"), "admin@escale.test"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].email").value("fatou@escale.test"));

        mockMvc.perform(as(get("/api/v1/users").param("q", "%"), "admin@escale.test"))
                .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(as(get("/api/v1/users").param("sort", "passwordHash"), "admin@escale.test"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sort"));
    }

    @Test
    void listingUsersDoesNotTriggerNPlusOneQueries() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        for (int i = 0; i < 15; i++) {
            data.user("agent" + i + "@escale.test", "TRANSIT_AGENT", "WAREHOUSE_KEEPER");
        }
        String bearer = auth.login(mockMvc, "admin@escale.test").bearer();
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/api/v1/users").param("size", "50").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(16))
                .andExpect(jsonPath("$.data.content[?(@.email == 'agent0@escale.test')].roles.length()").value(2));

        // 3 requêtes d'authentification + comptage + page + chargements groupés des rôles, quel que soit le volume.
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(8);
    }

    // ---------------------------------------------------------------- protection des comptes

    @Test
    void userCannotDisableOrChangeRolesOfThemselves() throws Exception {
        User admin = data.user("admin@escale.test", "ADMIN");

        mockMvc.perform(as(patch("/api/v1/users/{id}/disable", admin.getId()), "admin@escale.test"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SELF_MODIFICATION_FORBIDDEN"));
        mockMvc.perform(as(put("/api/v1/users/{id}/roles", admin.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("roleCodes", List.of("TRANSIT_AGENT")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("SELF_MODIFICATION_FORBIDDEN"));
    }

    @Test
    void lastActiveAdminCannotBeDisabledOrDemoted() throws Exception {
        User admin = data.user("admin@escale.test", "ADMIN");
        // Toutes les permissions sans le rôle ADMIN : seule la règle du dernier administrateur peut bloquer.
        data.customRoleWithAllPermissions("SECURITY_OFFICER");
        data.user("officer@escale.test", "SECURITY_OFFICER");

        mockMvc.perform(as(patch("/api/v1/users/{id}/disable", admin.getId()), "officer@escale.test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("LAST_ACTIVE_ADMIN"));
        mockMvc.perform(as(put("/api/v1/users/{id}/roles", admin.getId()), "officer@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("roleCodes", List.of("TRANSIT_AGENT")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("LAST_ACTIVE_ADMIN"));

        data.user("admin2@escale.test", "ADMIN");
        mockMvc.perform(as(patch("/api/v1/users/{id}/disable", admin.getId()), "admin2@escale.test"))
                .andExpect(status().isOk());
    }

    @Test
    void privilegeEscalationIsBlocked() throws Exception {
        User admin = data.user("admin@escale.test", "ADMIN");
        // Rôles construits pour le test : indépendants des permissions des rôles initiaux, qui évoluent à chaque lot.
        data.customRole("JUNIOR", Permissions.USER_READ);
        data.customRole("READER", Permissions.ROLE_READ);
        User junior = data.user("junior@escale.test", "JUNIOR");
        data.customRole("HR", Permissions.USER_READ, Permissions.ROLE_READ, Permissions.USER_ASSIGN_ROLES,
                Permissions.USER_RESET_PASSWORD);
        data.user("hr@escale.test", "HR");

        // Attribuer ADMIN sans en détenir les permissions.
        mockMvc.perform(as(put("/api/v1/users/{id}/roles", junior.getId()), "hr@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("roleCodes", List.of("ADMIN")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_PRIVILEGES"))
                .andExpect(jsonPath("$.detail", containsString("ROLE_MANAGE")));

        // Prendre le contrôle d'un compte plus privilégié en réinitialisant son mot de passe.
        mockMvc.perform(as(put("/api/v1/users/{id}/password", admin.getId()), "hr@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("newPassword", "Prise-De-Controle-2026"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_PRIVILEGES"));

        // Autorisé sur un compte moins privilégié.
        mockMvc.perform(as(put("/api/v1/users/{id}/roles", junior.getId()), "hr@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("roleCodes", List.of("JUNIOR", "READER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2));
    }

    @Test
    void roleChangesApplyToExistingSessionsImmediately() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        User manager = data.user("manager@escale.test", "TRANSIT_MANAGER");
        Tokens managerTokens = auth.login(mockMvc, "manager@escale.test");
        mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, managerTokens.bearer()))
                .andExpect(status().isOk());

        mockMvc.perform(as(put("/api/v1/users/{id}/roles", manager.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("roleCodes", List.of("TRANSIT_AGENT")))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, managerTokens.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateProfileDetectsEmailConflict() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        User agent = data.user("agent@escale.test", "TRANSIT_AGENT");
        data.user("other@escale.test", "TRANSIT_AGENT");

        mockMvc.perform(as(put("/api/v1/users/{id}", agent.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", "other@escale.test", "firstName", "A", "lastName", "B"))))
                .andExpect(status().isConflict());

        mockMvc.perform(as(put("/api/v1/users/{id}", agent.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("email", "agent@escale.test", "firstName", "Awa", "lastName", "Diop",
                                "phone", "+221 77 000 00 00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Awa"))
                .andExpect(jsonPath("$.data.phone").value("+221 77 000 00 00"));
    }

    // ---------------------------------------------------------------- outils

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String email) throws Exception {
        return request.header(HttpHeaders.AUTHORIZATION, auth.login(mockMvc, email).bearer());
    }

    private static Map<String, Object> newUser(String email, List<String> roleCodes) {
        return Map.of("email", email, "firstName", "Awa", "lastName", "Diop", "password", VALID_PASSWORD,
                "roleCodes", roleCodes);
    }
}
