package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.escale.client.entity.Client;
import com.escale.support.AbstractIntegrationTest;
import com.escale.user.entity.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class TransitDossierIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Client client;
    private User agentUser;
    private String agent;
    private String manager;
    private String accountant;

    @BeforeEach
    void setUpData() throws Exception {
        clock.setInstant(Instant.parse("2026-12-10T09:00:00Z"));
        client = data.client("Dakar Import");
        agentUser = data.user("agent@escale.test", "TRANSIT_AGENT");
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        data.user("accountant@escale.test", "ACCOUNTANT");
        agent = auth.login(mockMvc, "agent@escale.test").bearer();
        manager = auth.login(mockMvc, "manager@escale.test").bearer();
        accountant = auth.login(mockMvc, "accountant@escale.test").bearer();
    }

    // ---------------------------------------------------------------- numérotation

    @Test
    void numbersAreSequentialPerYearAndRestartOnNewYear() throws Exception {
        create(agent, dossier("Premier")).andExpect(jsonPath("$.data.dossierNumber").value("ESC-2026-00001"));
        create(agent, dossier("Deuxième")).andExpect(jsonPath("$.data.dossierNumber").value("ESC-2026-00002"));

        clock.setInstant(Instant.parse("2027-01-01T00:05:00Z"));
        String newYearAgent = auth.login(mockMvc, "agent@escale.test").bearer();
        create(newYearAgent, dossier("Nouvel an")).andExpect(jsonPath("$.data.dossierNumber").value("ESC-2027-00001"));
    }

    @Test
    void concurrentCreationsGetDistinctGapFreeNumbers() throws Exception {
        int threads = 20;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                int index = i;
                results.add(executor.submit(() -> {
                    start.await();
                    String body = create(agent, dossier("Concurrent " + index)).andExpect(status().isCreated())
                            .andReturn().getResponse().getContentAsString();
                    return JsonPath.read(body, "$.data.dossierNumber");
                }));
            }
            start.countDown();
            List<String> numbers = new ArrayList<>();
            for (Future<String> result : results) {
                numbers.add(result.get());
            }
            List<String> expected = new ArrayList<>();
            for (int i = 1; i <= threads; i++) {
                expected.add("ESC-2026-%05d".formatted(i));
            }
            assertThat(numbers).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    void failedCreationDoesNotConsumeANumber() throws Exception {
        Map<String, Object> invalid = dossier("Dates incohérentes");
        invalid.put("departureDate", "2026-12-05");
        invalid.put("arrivalDate", "2026-12-01");
        create(agent, invalid).andExpect(status().isBadRequest());

        data.deactivateClient(client.getId());
        create(agent, dossier("Client inactif"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CLIENT_INACTIVE"));

        Client other = data.client("Autre client");
        Map<String, Object> ok = dossier("Valide");
        ok.put("clientId", other.getId());
        create(agent, ok).andExpect(jsonPath("$.data.dossierNumber").value("ESC-2026-00001"));
    }

    @Test
    void numberSuppliedByFrontendIsRejected() throws Exception {
        Map<String, Object> body = dossier("Tentative");
        body.put("dossierNumber", "ESC-2026-99999");
        create(agent, body).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- cycle de vie

    @Test
    void fullLifecycleWithPermissionsAndHistory() throws Exception {
        String id = idOf(create(agent, dossier("Cycle complet"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/api/v1/transit/dossiers/")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.client.code").value(client.getCode())));

        changeStatus(agent, id, "OPEN", null, 0).andExpect(status().isOk());
        changeStatus(agent, id, "IN_PROGRESS", null, 1).andExpect(status().isOk());
        changeStatus(agent, id, "BLOCKED", null, 2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
        changeStatus(agent, id, "BLOCKED", "Documents douaniers manquants", 2).andExpect(status().isOk());
        changeStatus(agent, id, "IN_PROGRESS", null, 3).andExpect(status().isOk());
        changeStatus(agent, id, "COMPLETED", null, 4).andExpect(status().isOk());
        changeStatus(agent, id, "CLOSED", null, 5)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_PRIVILEGES"));
        changeStatus(manager, id, "CLOSED", null, 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.closedAt").value("2026-12-10T09:00:00Z"))
                .andExpect(jsonPath("$.data.editable").value(false));

        // Un dossier clôturé n'est plus modifiable et ne change plus de statut.
        Map<String, Object> edit = dossier("Modification tardive");
        edit.put("priority", "HIGH");
        edit.put("version", 6);
        mockMvc.perform(as(put("/api/v1/transit/dossiers/{id}", id), manager).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(edit)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
        changeStatus(manager, id, "IN_PROGRESS", "Réouverture", 6)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/history", id), accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7))
                .andExpect(jsonPath("$.data[0].oldStatus").doesNotExist())
                .andExpect(jsonPath("$.data[0].newStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data[3].newStatus").value("BLOCKED"))
                .andExpect(jsonPath("$.data[3].reason").value("Documents douaniers manquants"))
                .andExpect(jsonPath("$.data[3].changedBy.email").value("agent@escale.test"))
                .andExpect(jsonPath("$.data[6].changedBy.email").value("manager@escale.test"));

        // Archivage : réservé au responsable, puis exclu de la recherche par défaut.
        mockMvc.perform(as(patch("/api/v1/transit/dossiers/{id}/archive", id), agent)).andExpect(status().isForbidden());
        mockMvc.perform(as(patch("/api/v1/transit/dossiers/{id}/archive", id), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(true));
        search(Map.of()).andExpect(jsonPath("$.data.totalElements").value(0));
        search(Map.of("archived", "true")).andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void invalidTransitionsAndStaleVersionsAreRejected() throws Exception {
        String id = idOf(create(agent, dossier("Transitions")));

        changeStatus(agent, id, "COMPLETED", null, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                .andExpect(jsonPath("$.detail", containsString("OPEN")));
        changeStatus(agent, id, "OPEN", null, 0).andExpect(status().isOk());
        changeStatus(agent, id, "IN_PROGRESS", null, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONCURRENT_MODIFICATION"));
        mockMvc.perform(as(patch("/api/v1/transit/dossiers/{id}/archive", id), manager))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_ARCHIVABLE"));
        changeStatus(agent, id, "CANCELLED", "Erreur de saisie", 1)
                .andExpect(status().isForbidden());
        changeStatus(manager, id, "CANCELLED", "Erreur de saisie", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowedTransitions.length()").value(0));
    }

    @Test
    void updateValidatesAndPreservesConcurrentEdits() throws Exception {
        String id = idOf(create(agent, dossier("Avant modification")));
        Map<String, Object> edit = dossier("Après modification");
        edit.put("priority", "URGENT");
        edit.put("assignedUserId", agentUser.getId());
        edit.put("version", 0);

        // Désigner le responsable principal exige TRANSIT_DOSSIER_ASSIGN (LOT 5).
        mockMvc.perform(as(put("/api/v1/transit/dossiers/{id}", id), agent).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(edit)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_PRIVILEGES"));
        mockMvc.perform(as(put("/api/v1/transit/dossiers/{id}", id), manager).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(edit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subject").value("Après modification"))
                .andExpect(jsonPath("$.data.priority").value("URGENT"))
                .andExpect(jsonPath("$.data.assignedUser.email").value("agent@escale.test"))
                .andExpect(jsonPath("$.data.version").value(1));

        mockMvc.perform(as(put("/api/v1/transit/dossiers/{id}", id), manager).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(edit)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONCURRENT_MODIFICATION"));

        User accountantUser = data.user("compta2@escale.test", "ACCOUNTANT");
        edit.put("version", 1);
        edit.put("assignedUserId", accountantUser.getId());
        mockMvc.perform(as(put("/api/v1/transit/dossiers/{id}", id), manager).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(edit)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("assignedUserId"));
    }

    @Test
    void timestampsReturnedOnWriteMatchThoseReadBack() throws Exception {
        clock.setInstant(Instant.parse("2026-12-10T09:00:00.123456789Z"));
        String manager = auth.login(mockMvc, "manager@escale.test").bearer();
        String agentToken = auth.login(mockMvc, "agent@escale.test").bearer();
        String body = create(agentToken, dossier("Précision")).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.data.id");
        String createdAt = JsonPath.read(body, "$.data.createdAt");

        changeStatus(manager, id, "CANCELLED", "Test", 0);
        String closedBody = mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}", id), accountant))
                .andReturn().getResponse().getContentAsString();
        assertThat(createdAt).isEqualTo("2026-12-10T09:00:00.123456Z");
        assertThat((String) JsonPath.read(closedBody, "$.data.createdAt")).isEqualTo(createdAt);
    }

    // ---------------------------------------------------------------- autorisations et consultation

    @Test
    void permissionsAndLookups() throws Exception {
        mockMvc.perform(get("/api/v1/transit/dossiers")).andExpect(status().isUnauthorized());
        create(accountant, dossier("Interdit")).andExpect(status().isForbidden());
        String id = idOf(create(agent, dossier("Consultable")));

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}", id), accountant)).andExpect(status().isOk());
        mockMvc.perform(as(get("/api/v1/transit/dossiers/reference/{n}", "esc-2026-00001"), accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));
        mockMvc.perform(as(get("/api/v1/transit/dossiers/reference/{n}", "ESC-2026-09999"), accountant))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}", UUID.randomUUID()), accountant))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- recherche

    @Test
    void multiCriteriaSearch() throws Exception {
        Client other = data.client("Thiès Transit");
        Map<String, Object> urgent = dossier("Urgent maritime");
        urgent.put("priority", "URGENT");
        urgent.put("arrivalDate", "2026-12-20");
        urgent.put("estimatedDeliveryDate", "2026-12-28");
        urgent.put("assignedUserId", agentUser.getId());
        String urgentId = idOf(create(agent, urgent));

        Map<String, Object> air = dossier("Fret aérien");
        air.put("clientId", other.getId());
        air.put("transportMode", "AERIEN");
        air.put("dossierType", "EXPORT");
        air.put("arrivalDate", "2027-01-15");
        air.put("priority", "LOW");
        create(agent, air);

        Map<String, Object> normal = dossier("Routier normal");
        normal.put("transportMode", "ROUTIER");
        String normalId = idOf(create(agent, normal));
        changeStatus(agent, normalId, "OPEN", null, 0);

        search(Map.of("dossierNumber", "2026-00002")).andExpect(jsonPath("$.data.content[0].subject").value("Fret aérien"));
        search(Map.of("clientId", other.getId().toString())).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("transportMode", "AERIEN", "dossierType", "EXPORT")).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("priority", "URGENT")).andExpect(jsonPath("$.data.content[0].id").value(urgentId));
        search(Map.of("assignedUserId", agentUser.getId().toString())).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("arrivalFrom", "2026-12-01", "arrivalTo", "2026-12-31")).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("deliveryFrom", "2026-12-28", "deliveryTo", "2026-12-28")).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("createdFrom", "2026-12-10", "createdTo", "2026-12-10")).andExpect(jsonPath("$.data.totalElements").value(3));
        search(Map.of("createdFrom", "2026-12-11")).andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(as(get("/api/v1/transit/dossiers"), accountant).param("status", "DRAFT").param("status", "OPEN"))
                .andExpect(jsonPath("$.data.totalElements").value(3));
        mockMvc.perform(as(get("/api/v1/transit/dossiers"), accountant).param("status", "OPEN"))
                .andExpect(jsonPath("$.data.content[*].subject", containsInAnyOrder("Routier normal")));
        search(Map.of("sort", "priorityRank,desc"))
                .andExpect(jsonPath("$.data.content[0].priority").value("URGENT"))
                .andExpect(jsonPath("$.data.content[2].priority").value("LOW"));

        search(Map.of("arrivalFrom", "2026-12-31", "arrivalTo", "2026-12-01")).andExpect(status().isBadRequest());
        search(Map.of("sort", "notes")).andExpect(status().isBadRequest());
        search(Map.of("arrivalFrom", "31/12/2026")).andExpect(status().isBadRequest());
    }

    @Test
    void clientDossiersIncludeArchivedHistory() throws Exception {
        String id = idOf(create(agent, dossier("À archiver")));
        changeStatus(manager, id, "CANCELLED", "Doublon", 0);
        mockMvc.perform(as(patch("/api/v1/transit/dossiers/{id}/archive", id), manager));
        create(agent, dossier("Actif"));

        mockMvc.perform(as(get("/api/v1/clients/{id}/dossiers", client.getId()), accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
        mockMvc.perform(as(get("/api/v1/clients/{id}/dossiers", client.getId()), accountant).param("archived", "false"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(as(get("/api/v1/clients/{id}/dossiers", UUID.randomUUID()), accountant))
                .andExpect(status().isNotFound());
    }

    @Test
    void listingDoesNotTriggerNPlusOneQueries() throws Exception {
        for (int i = 0; i < 15; i++) {
            Client c = data.client("Client " + i);
            Map<String, Object> body = dossier("Dossier " + i);
            body.put("clientId", c.getId());
            body.put("assignedUserId", agentUser.getId());
            create(agent, body);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        search(Map.of("size", "50"))
                .andExpect(jsonPath("$.data.content.length()").value(15))
                .andExpect(jsonPath("$.data.content[0].client.code").exists())
                .andExpect(jsonPath("$.data.content[0].assignedUser.email").value("agent@escale.test"));

        // 3 requêtes d'authentification + page (clients et agents joints) + comptage.
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    // ---------------------------------------------------------------- intégrité

    @Test
    void databaseEnforcesDossierInvariants() throws Exception {
        String id = idOf(create(agent, dossier("Invariants")));
        assertThatThrownBy(() -> jdbcTemplate.update(
                "update transit_dossier set status = 'CLOSED' where id = ?::uuid", id))
                .as("clôture sans date de clôture")
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "update transit_dossier set archived_at = now() where id = ?::uuid", id))
                .as("archivage d'un dossier non terminé")
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "update transit_dossier set dossier_number = 'ESC-26-1' where id = ?::uuid", id))
                .as("format du numéro")
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------------------------------------------------------------- outils

    private Map<String, Object> dossier(String subject) {
        Map<String, Object> body = new HashMap<>();
        body.put("clientId", client.getId());
        body.put("dossierType", "IMPORT");
        body.put("transportMode", "MARITIME");
        body.put("subject", subject);
        body.put("originCountry", "CN");
        body.put("destinationCountry", "SN");
        body.put("departureDate", LocalDate.of(2026, 11, 20).toString());
        return body;
    }

    private ResultActions create(String bearer, Map<String, ?> body) throws Exception {
        return mockMvc.perform(as(post("/api/v1/transit/dossiers"), bearer)
                .contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }

    private ResultActions changeStatus(String bearer, String id, String status, String reason, long version)
            throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("status", status);
        body.put("reason", reason);
        body.put("version", version);
        return mockMvc.perform(as(patch("/api/v1/transit/dossiers/{id}/status", id), bearer)
                .contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }

    private ResultActions search(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = as(get("/api/v1/transit/dossiers"), accountant);
        params.forEach(request::param);
        return mockMvc.perform(request);
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String bearer) {
        return request.header(HttpHeaders.AUTHORIZATION, bearer);
    }

    private static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    }
}
