package com.escale.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.escale.support.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class ClientIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String managerBearer;
    private String agentBearer;
    private String accountantBearer;

    @BeforeEach
    void users() throws Exception {
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        data.user("agent@escale.test", "TRANSIT_AGENT");
        data.user("accountant@escale.test", "ACCOUNTANT");
        managerBearer = auth.login(mockMvc, "manager@escale.test").bearer();
        agentBearer = auth.login(mockMvc, "agent@escale.test").bearer();
        accountantBearer = auth.login(mockMvc, "accountant@escale.test").bearer();
    }

    // ---------------------------------------------------------------- autorisations

    @Test
    void permissionsFollowRoles() throws Exception {
        mockMvc.perform(get("/api/v1/clients")).andExpect(status().isUnauthorized());
        mockMvc.perform(with(get("/api/v1/clients"), accountantBearer)).andExpect(status().isOk());
        createClient(accountantBearer, client("Lecture Seule SARL")).andExpect(status().isForbidden());

        String id = idOf(createClient(agentBearer, client("Agent Import")).andExpect(status().isCreated()));
        mockMvc.perform(with(patch("/api/v1/clients/{id}/deactivate", id), agentBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(with(patch("/api/v1/clients/{id}/deactivate", id), managerBearer))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- création / consultation

    @Test
    void createAssignsSequentialCodesAndNormalizesData() throws Exception {
        Map<String, Object> body = client("  Société   Dakar Import ");
        body.put("ninea", "0012345 2G3");
        body.put("email", "Contact@SDI.sn");
        body.put("countryCode", "sn");

        createClient(agentBearer, body)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/api/v1/clients/")))
                .andExpect(jsonPath("$.data.code").value("CLI-00001"))
                .andExpect(jsonPath("$.data.companyName").value("Société Dakar Import"))
                .andExpect(jsonPath("$.data.ninea").value("00123452G3"))
                .andExpect(jsonPath("$.data.email").value("contact@sdi.sn"))
                .andExpect(jsonPath("$.data.countryCode").value("SN"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.version").value(0));
        createClient(agentBearer, client("Second Client")).andExpect(jsonPath("$.data.code").value("CLI-00002"));

        mockMvc.perform(with(get("/api/v1/clients/code/{code}", "cli-00002"), accountantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("Second Client"));
    }

    @Test
    void codeSuppliedByClientIsRejected() throws Exception {
        Map<String, Object> body = client("Tentative");
        body.put("code", "CLI-99999");
        createClient(agentBearer, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_REQUEST"));
    }

    @Test
    void validationAndDuplicateErrors() throws Exception {
        createClient(agentBearer, Map.of("companyName", " ", "countryCode", "SEN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItems("clientType", "companyName", "countryCode")));

        Map<String, Object> unknownCountry = client("Pays Inconnu");
        unknownCountry.put("countryCode", "XX");
        createClient(agentBearer, unknownCountry)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("countryCode"));

        Map<String, Object> first = client("Premier");
        first.put("nif", "NIF-0001");
        createClient(agentBearer, first).andExpect(status().isCreated());
        Map<String, Object> duplicate = client("Doublon");
        duplicate.put("nif", "nif 0001");
        createClient(agentBearer, duplicate)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(with(get("/api/v1/clients/{id}", UUID.randomUUID()), agentBearer))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- modification concurrente

    @Test
    void staleVersionIsRejectedInsteadOfOverwriting() throws Exception {
        String id = idOf(createClient(agentBearer, client("Version Initiale")));

        Map<String, Object> firstEdit = client("Modifié par le responsable");
        firstEdit.put("version", 0);
        mockMvc.perform(with(put("/api/v1/clients/{id}", id), managerBearer).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(firstEdit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));

        Map<String, Object> staleEdit = client("Modifié par l'agent");
        staleEdit.put("version", 0);
        mockMvc.perform(with(put("/api/v1/clients/{id}", id), agentBearer).contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(staleEdit)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONCURRENT_MODIFICATION"));

        mockMvc.perform(with(get("/api/v1/clients/{id}", id), agentBearer))
                .andExpect(jsonPath("$.data.companyName").value("Modifié par le responsable"));
    }

    // ---------------------------------------------------------------- recherche

    @Test
    void searchCombinesCriteriaWithPagination() throws Exception {
        createClient(agentBearer, client("Dakar Logistique", "COMPANY", "Dakar", "SN"));
        createClient(agentBearer, client("Thiès Transit", "COMPANY", "Thiès", "SN"));
        createClient(agentBearer, client("Ministère du Commerce", "PUBLIC_INSTITUTION", "Dakar", "SN"));
        String abidjan = idOf(createClient(agentBearer, client("Abidjan Fret", "COMPANY", "Abidjan", "CI")));
        mockMvc.perform(with(patch("/api/v1/clients/{id}/deactivate", abidjan), managerBearer));

        search(Map.of("q", "dakar")).andExpect(jsonPath("$.data.totalElements").value(1));
        search(Map.of("city", "DAKAR")).andExpect(jsonPath("$.data.totalElements").value(2));
        search(Map.of("clientType", "COMPANY", "countryCode", "sn")).andExpect(jsonPath("$.data.totalElements").value(2));
        search(Map.of("status", "INACTIVE"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].companyName").value("Abidjan Fret"));
        search(Map.of("q", "CLI-0000")).andExpect(jsonPath("$.data.totalElements").value(4));
        search(Map.of("size", "2", "sort", "code,desc"))
                .andExpect(jsonPath("$.data.content[0].code").value("CLI-00004"))
                .andExpect(jsonPath("$.data.totalPages").value(2));
        search(Map.of("sort", "notes")).andExpect(status().isBadRequest());
        search(Map.of("clientType", "INCONNU")).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- contacts

    @Test
    void contactsLifecycleWithSinglePrimary() throws Exception {
        String clientId = idOf(createClient(agentBearer, client("Client Avec Contacts")));

        String awa = idOf(addContact(clientId, contact("Awa", "Diop", "awa@client.sn", true)).andExpect(status().isCreated()));
        String moussa = idOf(addContact(clientId, contact("Moussa", "Ndiaye", "moussa@client.sn", true)));

        mockMvc.perform(with(get("/api/v1/clients/{id}/contacts", clientId), accountantBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(moussa))
                .andExpect(jsonPath("$.data[0].primary").value(true))
                .andExpect(jsonPath("$.data[1].primary").value(false));

        Map<String, Object> unreachable = contact("Sans", "Coordonnées", null, false);
        addContact(clientId, unreachable)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        mockMvc.perform(with(put("/api/v1/clients/{c}/contacts/{id}", clientId, awa), agentBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auth.json(contact("Awa", "Diop Fall", "awa@client.sn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastName").value("Diop Fall"))
                .andExpect(jsonPath("$.data.primary").value(true));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from client_contact where client_id = ?::uuid and is_primary", Integer.class, clientId))
                .isEqualTo(1);

        String otherClient = idOf(createClient(agentBearer, client("Autre Client")));
        // Un contact n'est accessible que via son propre client.
        mockMvc.perform(with(delete("/api/v1/clients/{c}/contacts/{id}", otherClient, awa), agentBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(with(delete("/api/v1/clients/{c}/contacts/{id}", clientId, awa), accountantBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(with(delete("/api/v1/clients/{c}/contacts/{id}", clientId, awa), agentBearer))
                .andExpect(status().isNoContent());
    }

    // ---------------------------------------------------------------- intégrité

    @Test
    void databaseEnforcesClientInvariants() {
        jdbcTemplate.update(insertClient("CLI-90001", null));
        jdbcTemplate.update(insertClient("CLI-90002", null));

        assertThatThrownBy(() -> jdbcTemplate.update(insertClient("CLI-90003", "'DUPLIQUE1'") + ";" + insertClient("CLI-90004", "'DUPLIQUE1'")))
                .as("NINEA unique lorsqu'il est renseigné ; plusieurs NULL autorisés")
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(insertClient("MAUVAIS", null)))
                .as("format du code")
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void fragmentSearchOnCompanyNameCanUseTrigramIndex() {
        // Même forme de prédicat que celle générée par ClientSpecifications (lower(...) like ? escape '\\').
        String plan = jdbcTemplate.execute((ConnectionCallback<String>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("set enable_seqscan = off");
                StringBuilder lines = new StringBuilder();
                try (var rs = statement.executeQuery(
                        "explain select * from client where lower(company_name) like '%dakar%' escape '\\'")) {
                    while (rs.next()) {
                        lines.append(rs.getString(1)).append('\n');
                    }
                }
                statement.execute("reset enable_seqscan");
                return lines.toString();
            }
        });
        assertThat(plan).contains("ix_client_company_name_trgm");
    }

    @Test
    void concurrentCreationsNeverShareACode() throws Exception {
        int threads = 10;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                int index = i;
                results.add(executor.submit(() -> {
                    start.await();
                    String body = createClient(agentBearer, client("Concurrent " + index))
                            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
                    return JsonPath.read(body, "$.data.code");
                }));
            }
            start.countDown();
            Set<String> codes = new HashSet<>();
            for (Future<String> result : results) {
                codes.add(result.get());
            }
            assertThat(codes).hasSize(threads).allMatch(code -> code.matches("CLI-\\d{5}"));
        }
    }

    // ---------------------------------------------------------------- outils

    private static Map<String, Object> client(String name) {
        return client(name, "COMPANY", "Dakar", "SN");
    }

    private static Map<String, Object> client(String name, String type, String city, String country) {
        Map<String, Object> body = new HashMap<>();
        body.put("companyName", name);
        body.put("clientType", type);
        body.put("city", city);
        body.put("countryCode", country);
        return body;
    }

    private static Map<String, Object> contact(String firstName, String lastName, String email, boolean primary) {
        Map<String, Object> body = new HashMap<>();
        body.put("firstName", firstName);
        body.put("lastName", lastName);
        body.put("email", email);
        body.put("primary", primary);
        return body;
    }

    private ResultActions createClient(String bearer, Map<String, ?> body) throws Exception {
        return mockMvc.perform(with(post("/api/v1/clients"), bearer)
                .contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }

    private ResultActions addContact(String clientId, Map<String, ?> body) throws Exception {
        return mockMvc.perform(with(post("/api/v1/clients/{id}/contacts", clientId), agentBearer)
                .contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }

    private ResultActions search(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = with(get("/api/v1/clients"), accountantBearer);
        params.forEach(request::param);
        return mockMvc.perform(request);
    }

    private static MockHttpServletRequestBuilder with(MockHttpServletRequestBuilder request, String bearer) {
        return request.header(HttpHeaders.AUTHORIZATION, bearer);
    }

    private static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    }

    private static String insertClient(String code, String ninea) {
        return """
                insert into client (id, code, company_name, client_type, ninea, country_code, created_at, updated_at)
                values (gen_random_uuid(), '%s', 'Test', 'COMPANY', %s, 'SN', now(), now())""".formatted(code, ninea);
    }
}
