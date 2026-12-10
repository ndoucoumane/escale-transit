package com.escale.role;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.escale.permission.Permissions;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class RoleManagementIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private RoleRepository roleRepository;

    @Test
    void listsSeededRolesAndPermissions() throws Exception {
        data.user("manager@escale.test", "TRANSIT_MANAGER");

        mockMvc.perform(as(get("/api/v1/roles"), "manager@escale.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data[*].code", hasItem("ADMIN")));
        mockMvc.perform(as(get("/api/v1/permissions"), "manager@escale.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", hasItem(Permissions.USER_READ)));
    }

    @Test
    void createUpdateAndDeleteCustomRole() throws Exception {
        data.user("admin@escale.test", "ADMIN");

        String body = mockMvc.perform(as(post("/api/v1/roles"), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("code", "AUDITOR", "name", "Auditeur",
                                "permissionCodes", List.of(Permissions.USER_READ)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.permissions[0].code").value(Permissions.USER_READ))
                .andExpect(jsonPath("$.data.systemRole").value(false))
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(body, "$.data.id");

        mockMvc.perform(as(post("/api/v1/roles"), "admin@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("code", "AUDITOR", "name", "Doublon", "permissionCodes", List.of()))))
                .andExpect(status().isConflict());

        mockMvc.perform(as(put("/api/v1/roles/{id}/permissions", id), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("permissionCodes", List.of(Permissions.USER_READ, Permissions.ROLE_READ)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions.length()").value(2));

        mockMvc.perform(as(put("/api/v1/roles/{id}/permissions", id), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("permissionCodes", List.of("PERMISSION_INEXISTANTE")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("permissionCodes"));

        mockMvc.perform(as(delete("/api/v1/roles/{id}", id), "admin@escale.test"))
                .andExpect(status().isNoContent());
    }

    @Test
    void getAndRenameRoleButNeverChangeItsCode() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        Role agent = roleRepository.findByCode("TRANSIT_AGENT").orElseThrow();

        mockMvc.perform(as(get("/api/v1/roles/{id}", agent.getId()), "admin@escale.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("TRANSIT_AGENT"))
                .andExpect(jsonPath("$.data.systemRole").value(true));

        mockMvc.perform(as(put("/api/v1/roles/{id}", agent.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("name", "  Déclarant  ", "description", "Agent déclarant en douane"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Déclarant"))
                .andExpect(jsonPath("$.data.code").value("TRANSIT_AGENT"));

        // Le code n'est pas un champ modifiable : le transmettre est refusé.
        mockMvc.perform(as(put("/api/v1/roles/{id}", agent.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("name", "X", "code", "PIRATE"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(get("/api/v1/roles/{id}", UUID.randomUUID()), "admin@escale.test"))
                .andExpect(status().isNotFound());
    }

    @Test
    void systemRolesAreProtected() throws Exception {
        data.user("admin@escale.test", "ADMIN");
        Role admin = roleRepository.findByCode("ADMIN").orElseThrow();
        Role agent = roleRepository.findByCode("TRANSIT_AGENT").orElseThrow();

        mockMvc.perform(as(put("/api/v1/roles/{id}/permissions", admin.getId()), "admin@escale.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("permissionCodes", List.of()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SYSTEM_ROLE_PROTECTED"));
        mockMvc.perform(as(delete("/api/v1/roles/{id}", agent.getId()), "admin@escale.test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SYSTEM_ROLE_PROTECTED"));
    }

    @Test
    void roleInUseCannotBeDeletedAndRoleManagerCannotGrantWhatTheyLack() throws Exception {
        Role custom = data.customRole("LIMITED_ADMIN", Permissions.ROLE_READ, Permissions.ROLE_MANAGE);
        data.user("limited@escale.test", "LIMITED_ADMIN");

        mockMvc.perform(as(delete("/api/v1/roles/{id}", custom.getId()), "limited@escale.test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ROLE_IN_USE"));

        mockMvc.perform(as(post("/api/v1/roles"), "limited@escale.test").contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(Map.of("code", "SNEAKY", "name", "Sournois",
                                "permissionCodes", List.of(Permissions.USER_RESET_PASSWORD)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_PRIVILEGES"));
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String email) throws Exception {
        return request.header(HttpHeaders.AUTHORIZATION, auth.login(mockMvc, email).bearer());
    }
}
