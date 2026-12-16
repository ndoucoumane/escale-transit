package com.escale.transit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.escale.client.entity.Client;
import com.escale.support.AbstractIntegrationTest;
import com.escale.user.entity.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class TransitDocumentsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Client client;
    private User awa;
    private User moussa;
    private String agent;
    private String manager;
    private String accountant;

    @BeforeEach
    void setUpData() throws Exception {
        client = data.client("Dakar Import");
        awa = data.user("awa@escale.test", "TRANSIT_AGENT");
        moussa = data.user("moussa@escale.test", "TRANSIT_AGENT");
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        data.user("accountant@escale.test", "ACCOUNTANT");
        agent = auth.login(mockMvc, "awa@escale.test").bearer();
        manager = auth.login(mockMvc, "manager@escale.test").bearer();
        accountant = auth.login(mockMvc, "accountant@escale.test").bearer();
    }

    // ---------------------------------------------------------------- déclarations

    @Test
    void declarationsLifecycle() throws Exception {
        String dossierId = newDossier("Déclarations");

        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent,
                declaration("10S-2026-00123", "Dakar Port"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.customsStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.customsOffice").value("DAKAR PORT")));
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, declaration("10s-2026-00123", "dakar port"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
        // Même numéro, autre bureau : autorisé.
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, declaration("10S-2026-00123", "Dakar Aéroport"))
                .andExpect(status().isCreated());
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), accountant, declaration("X-1", "Dakar"))
                .andExpect(status().isForbidden());

        Map<String, Object> lodged = declaration("10S-2026-00123", "Dakar Port");
        lodged.put("customsStatus", "LODGED");
        lodged.put("customsCircuit", "YELLOW");
        lodged.put("version", 0);
        write(put("/api/v1/transit/declarations/{id}", id), agent, lodged)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customsCircuit").value("YELLOW"))
                .andExpect(jsonPath("$.data.deletable").value(false));
        mockMvc.perform(as(delete("/api/v1/transit/declarations/{id}", id), agent))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DECLARATION_NOT_DELETABLE"));

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/declarations", dossierId), accountant))
                .andExpect(jsonPath("$.data.length()").value(2));
        mockMvc.perform(as(get("/api/v1/transit/declarations"), accountant).param("number", "2026-001"))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].dossierNumber").value("ESC-2026-00001"));
    }

    // ---------------------------------------------------------------- BL

    @Test
    void billsOfLadingUniquePerDossierButShareableAcrossDossiers() throws Exception {
        String first = newDossier("Groupage 1");
        String second = newDossier("Groupage 2");

        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", first), agent, bl("MEDU 1234567"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.blNumber").value("MEDU1234567")));
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", first), agent, bl("medu1234567"))
                .andExpect(status().isConflict());
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", second), agent, bl("MEDU1234567"))
                .andExpect(status().isCreated());

        mockMvc.perform(as(get("/api/v1/transit/bills-of-lading"), accountant).param("number", "medu123"))
                .andExpect(jsonPath("$.data.totalElements").value(2));
        mockMvc.perform(as(delete("/api/v1/transit/bills-of-lading/{id}", id), agent)).andExpect(status().isNoContent());
        mockMvc.perform(as(get("/api/v1/transit/bills-of-lading/{id}", id), agent)).andExpect(status().isNotFound());
    }

    @Test
    void billOfLadingTypesAreOriginalSeawayBillOrCopy() throws Exception {
        String dossierId = newDossier("Types de BL");

        Map<String, Object> seaway = bl("SWB001");
        seaway.put("blType", "SEAWAY_BILL");
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, seaway)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.blType").value("SEAWAY_BILL")));

        Map<String, Object> copy = bl("SWB001");
        copy.put("blType", "COPY");
        copy.put("version", 0);
        write(put("/api/v1/transit/bills-of-lading/{id}", id), agent, copy)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.blType").value("COPY"));

        // Les anciens types (master, house, autre) n'existent plus.
        Map<String, Object> master = bl("SWB002");
        master.put("blType", "MASTER");
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, master)
                .andExpect(status().isBadRequest());
    }

    @Test
    void freightPayableElsewhereRequiresItsPlace() throws Exception {
        String dossierId = newDossier("BL et conditions de fret");

        Map<String, Object> elsewhere = bl("FRT001");
        elsewhere.put("freightTerms", "PAYABLE_ELSEWHERE");
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, elsewhere)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("freightPayableAt"));

        elsewhere.put("freightPayableAt", "Paris");
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, elsewhere)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.freightTerms").value("PAYABLE_ELSEWHERE"))
                .andExpect(jsonPath("$.data.freightPayableAt").value("Paris")));

        Map<String, Object> collect = bl("FRT001");
        collect.put("freightTerms", "COLLECT");
        collect.put("freightPayableAt", "Paris");
        collect.put("version", 0);
        write(put("/api/v1/transit/bills-of-lading/{id}", id), agent, collect)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.freightTerms").value("COLLECT"))
                .andExpect(jsonPath("$.data.freightPayableAt").doesNotExist());
    }

    // ---------------------------------------------------------------- LTA

    @Test
    void airWaybillsAreRecordedSearchedAndCountedInTheSummary() throws Exception {
        String dossierId = newDossier("Fret aérien", "AERIEN");
        String other = newDossier("Groupage aérien", "AERIEN");

        Map<String, Object> mawb = awb("057 1234 5675");
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/air-waybills", dossierId), agent, mawb)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.awbNumber").value("05712345675"))
                .andExpect(jsonPath("$.data.awbType").value("MASTER"))
                .andExpect(jsonPath("$.data.flightNumber").value("AF718"))
                .andExpect(jsonPath("$.data.packageCount").value(12))
                .andExpect(jsonPath("$.data.chargeableWeightKg").value(420.0)));
        write(post("/api/v1/transit/dossiers/{id}/air-waybills", dossierId), agent, awb("05712345675"))
                .andExpect(status().isConflict());
        // Une MAWB de groupage peut couvrir plusieurs dossiers.
        write(post("/api/v1/transit/dossiers/{id}/air-waybills", other), agent, awb("05712345675"))
                .andExpect(status().isCreated());

        Map<String, Object> light = awb("057-999");
        light.put("chargeableWeightKg", 100);
        write(post("/api/v1/transit/dossiers/{id}/air-waybills", dossierId), agent, light)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("chargeableWeightKg"));

        Map<String, Object> house = awb("HAWB-001");
        house.put("awbType", "HOUSE");
        house.put("version", 0);
        write(put("/api/v1/transit/air-waybills/{id}", id), agent, house)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.awbNumber").value("HAWB-001"))
                .andExpect(jsonPath("$.data.awbType").value("HOUSE"));

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/air-waybills", dossierId), accountant))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(as(get("/api/v1/transit/air-waybills"), accountant).param("number", "hawb"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(as(get("/api/v1/transit/dossiers"), accountant).param("awbNumber", "hawb-00"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(dossierId));

        // Frais de LTA, dans la liste des natures de frais.
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant, fee("AIR_WAYBILL", 25000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.feeType").value("AIR_WAYBILL"));
        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/summary", dossierId), accountant))
                .andExpect(jsonPath("$.data.airWaybillCount").value(1))
                .andExpect(jsonPath("$.data.billOfLadingCount").value(0));
    }

    @Test
    void airWaybillAttachmentsFollowTheirAirWaybill() throws Exception {
        String dossierId = newDossier("LTA et pièces jointes", "AERIEN");
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/air-waybills", dossierId), agent, awb("057-555")));
        byte[] pdf = "%PDF-1.7 lta".getBytes(StandardCharsets.US_ASCII);

        String attachmentId = idOf(mockMvc.perform(as(multipart("/api/v1/transit/air-waybills/{id}/attachments", id)
                        .file(new MockMultipartFile("file", "LTA 057-555.pdf", "application/pdf", pdf)), agent))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.ownerType").value("AIR_WAYBILL"))
                .andExpect(jsonPath("$.data.ownerId").value(id)));
        mockMvc.perform(as(get("/api/v1/transit/air-waybills/{id}/attachments", id), accountant))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(as(multipart("/api/v1/transit/air-waybills/{id}/attachments", id)
                        .file(new MockMultipartFile("file", "lta.pdf", "application/pdf", pdf)), accountant))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(delete("/api/v1/transit/air-waybills/{id}", id), agent)).andExpect(status().isNoContent());
        mockMvc.perform(as(get("/api/v1/transit/air-waybills/{id}", id), agent)).andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/v1/transit/attachments/{id}/content", attachmentId), agent))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- conteneurs

    @Test
    void containerReuseFollowsDossierLifecycle() throws Exception {
        String first = newDossier("Premier voyage");
        String second = newDossier("Second voyage");

        String association = idOf(write(post("/api/v1/transit/dossiers/{id}/containers", first), agent,
                container("csqu 305438-3", "DRY", 20))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.container.containerNumber").value("CSQU3054383"))
                .andExpect(jsonPath("$.data.sealNumber").value("SL-001")));
        write(post("/api/v1/transit/dossiers/{id}/containers", second), agent, container("CSQU3054383", null, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONTAINER_IN_USE"));
        write(post("/api/v1/transit/dossiers/{id}/containers", second), agent, container("CSQU3054383", "REEFER", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONTAINER_MISMATCH"));
        write(post("/api/v1/transit/dossiers/{id}/containers", second), agent, container("CSQU3054384", "DRY", 20))
                .andExpect(status().isBadRequest());

        // Livraison du premier dossier : le conteneur est libéré pour l'opération suivante.
        advance(first, "IN_PROGRESS", "COMPLETED");
        write(post("/api/v1/transit/dossiers/{id}/containers", second), agent, container("CSQU3054383", null, null))
                .andExpect(status().isCreated());

        String containerId = JsonPath.read(mockMvc.perform(as(get("/api/v1/transit/containers/search"), accountant)
                        .param("number", "3054383"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString(), "$.data.content[0].id");
        mockMvc.perform(as(get("/api/v1/transit/containers/{id}", containerId), accountant))
                .andExpect(jsonPath("$.data.usages.length()").value(2));

        Map<String, Object> load = new HashMap<>(Map.of("sealNumber", "sl-002", "grossWeightKg", 18000, "packageCount", 350, "version", 0));
        // Dossier livré mais pas encore clôturé : son rattachement reste modifiable.
        write(put("/api/v1/transit/dossiers/{d}/containers/{a}", first, association), agent, load)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sealNumber").value("SL-002"));
    }

    @Test
    void containerFreeTimeIsComputedAndRaisesAlerts() throws Exception {
        String dossierId = newDossier("Surestaries");
        LocalDate today = clock.instant().atZone(ZoneId.of("Africa/Dakar")).toLocalDate();
        Map<String, Object> body = container("CSQU3054383", "DRY", 20);
        body.put("dischargeDate", today.minusDays(8).toString());
        body.put("demurrageFreeDays", 10);
        body.put("demurrageDailyRate", 25000);
        String association = idOf(write(post("/api/v1/transit/dossiers/{id}/containers", dossierId), agent, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.demurrage.status").value("EXPIRING"))
                .andExpect(jsonPath("$.data.demurrage.lastFreeDay").value(today.plusDays(1).toString()))
                .andExpect(jsonPath("$.data.demurrage.daysRemaining").value(1))
                .andExpect(jsonPath("$.data.detention.status").value("NOT_TRACKED")));

        // Circuit rouge en cours sur le dossier : signalé avec l'alerte.
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, Map.of(
                "declarationNumber", "C2026-9", "customsOffice", "Dakar Port", "customsStatus", "UNDER_INSPECTION",
                "customsCircuit", "RED")).andExpect(status().isCreated());

        mockMvc.perform(as(get("/api/v1/transit/containers/free-time-alerts"), accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].containerNumber").value("CSQU3054383"))
                .andExpect(jsonPath("$.data[0].kind").value("DEMURRAGE"))
                .andExpect(jsonPath("$.data[0].freeDays").value(10))
                .andExpect(jsonPath("$.data[0].daysRemaining").value(1))
                .andExpect(jsonPath("$.data[0].redCircuit").value(true));

        // Sortie du port deux jours après la franchise : surestaries closes, détention qui démarre.
        Map<String, Object> update = new HashMap<>(Map.of("dischargeDate", today.minusDays(8).toString(),
                "demurrageFreeDays", 10, "demurrageDailyRate", 25000, "detentionFreeDays", 7, "version", 0));
        update.put("portExitDate", today.plusDays(3).toString());
        write(put("/api/v1/transit/dossiers/{d}/containers/{a}", dossierId, association), agent, update)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("portExitDate"));
        update.put("portExitDate", today.toString());
        update.put("dischargeDate", today.minusDays(11).toString());
        write(put("/api/v1/transit/dossiers/{d}/containers/{a}", dossierId, association), agent, update)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.demurrage.status").value("ENDED_LATE"))
                .andExpect(jsonPath("$.data.demurrage.daysExceeded").value(2))
                .andExpect(jsonPath("$.data.demurrage.penaltyAmount").value(50000))
                .andExpect(jsonPath("$.data.detention.status").value("RUNNING"))
                .andExpect(jsonPath("$.data.detention.daysRemaining").value(6));

        mockMvc.perform(as(get("/api/v1/transit/containers/free-time-alerts"), accountant))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void concurrentAttachOfSameNewContainerToTwoDossiersSucceedsOnce() throws Exception {
        List<String> dossierIds = List.of(newDossier("Concurrent A"), newDossier("Concurrent B"));
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            for (String dossierId : dossierIds) {
                results.add(executor.submit(() -> {
                    start.await();
                    return write(post("/api/v1/transit/dossiers/{id}/containers", dossierId), agent,
                            container("MSKU9070323", "DRY", 40)).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from dossier_container", Integer.class)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- affectations

    @Test
    void assignmentsKeepHistoryAndSyncLeadAgent() throws Exception {
        String dossierId = newDossier("Affectations");

        assign(agent, dossierId, awa, "LEAD").andExpect(status().isForbidden());
        assign(manager, dossierId, awa, "LEAD").andExpect(status().isOk());
        assign(manager, dossierId, moussa, "SUPPORT").andExpect(status().isOk());
        dossier(dossierId).andExpect(jsonPath("$.data.assignedUser.email").value("awa@escale.test"));

        // Moussa devient responsable : Awa n'est plus LEAD, l'affectation SUPPORT de Moussa est clôturée.
        assign(manager, dossierId, moussa, "LEAD").andExpect(jsonPath("$.data.roleInDossier").value("LEAD"));
        dossier(dossierId).andExpect(jsonPath("$.data.assignedUser.email").value("moussa@escale.test"));
        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/assignments", dossierId), accountant))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/assignments", dossierId), accountant).param("includeHistory", "true"))
                .andExpect(jsonPath("$.data.length()").value(3));

        // Recherche par agent affecté (affectation active, quel que soit le rôle).
        assign(manager, dossierId, awa, "SUPPORT");
        mockMvc.perform(as(get("/api/v1/transit/dossiers"), accountant).param("assignedUserId", awa.getId().toString()))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        List<String> leadIds = JsonPath.read(mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/assignments", dossierId), accountant))
                .andReturn().getResponse().getContentAsString(), "$.data[?(@.roleInDossier == 'LEAD')].id");
        String leadAssignment = leadIds.get(0);
        mockMvc.perform(as(delete("/api/v1/transit/dossiers/{d}/assignments/{a}", dossierId, leadAssignment), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        dossier(dossierId).andExpect(jsonPath("$.data.assignedUser").doesNotExist());

        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into dossier_assignment (id, dossier_id, user_id, role_in_dossier, assigned_at)
                values (gen_random_uuid(), ?::uuid, ?, 'LEAD', now()), (gen_random_uuid(), ?::uuid, ?, 'LEAD', now())""",
                dossierId, awa.getId(), dossierId, moussa.getId()))
                .as("deux responsables principaux actifs").isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------------------------------------------------------------- règles transverses

    @Test
    void terminalDossierRefusesEveryChange() throws Exception {
        String dossierId = newDossier("Annulé");
        String blId = idOf(write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, bl("MEDU1")));
        write(patch("/api/v1/transit/dossiers/{id}/status", dossierId), manager,
                Map.of("status", "CANCELLED", "reason", "Doublon", "version", 0)).andExpect(status().isOk());

        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, declaration("D-1", "Dakar"))
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, bl("MEDU2"))
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
        write(post("/api/v1/transit/dossiers/{id}/containers", dossierId), agent, container("CSQU3054383", "DRY", 20))
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
        assign(manager, dossierId, awa, "LEAD").andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
        mockMvc.perform(as(delete("/api/v1/transit/bills-of-lading/{id}", blId), agent))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DOSSIER_NOT_EDITABLE"));
    }

    @Test
    void summaryAndSearchByDocumentNumbers() throws Exception {
        String dossierId = newDossier("Synthèse");
        newDossier("Autre dossier");
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, declaration("10S-77", "Dakar"));
        Map<String, Object> released = declaration("10S-78", "Dakar");
        released.put("customsStatus", "RELEASED");
        write(post("/api/v1/transit/dossiers/{id}/declarations", dossierId), agent, released);
        write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, bl("MEDU9876543"));
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), agent, fee("PORT_TAX", 100000));
        Map<String, Object> paidFee = fee("HANDLING", 50000.50);
        paidFee.put("paymentStatus", "PAID");
        paidFee.put("paidDate", "2026-12-02");
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), agent, paidFee);
        Map<String, Object> c1 = container("CSQU3054383", "DRY", 20);
        c1.put("grossWeightKg", 12000.50);
        Map<String, Object> c2 = container("MSKU9070323", "DRY", 40);
        c2.put("grossWeightKg", 20000);
        write(post("/api/v1/transit/dossiers/{id}/containers", dossierId), agent, c1);
        write(post("/api/v1/transit/dossiers/{id}/containers", dossierId), agent, c2);
        assign(manager, dossierId, awa, "LEAD");

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/summary", dossierId), accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.declarations.total").value(2))
                .andExpect(jsonPath("$.data.declarations.byStatus.RELEASED").value(1))
                .andExpect(jsonPath("$.data.billOfLadingCount").value(1))
                .andExpect(jsonPath("$.data.containers.count").value(2))
                .andExpect(jsonPath("$.data.containers.totalGrossWeightKg").value(32000.5))
                .andExpect(jsonPath("$.data.containers.totalPackages").value(800))
                .andExpect(jsonPath("$.data.fees[0].currency").value("XOF"))
                .andExpect(jsonPath("$.data.fees[0].count").value(2))
                .andExpect(jsonPath("$.data.fees[0].total").value(150000.5))
                .andExpect(jsonPath("$.data.fees[0].paid").value(50000.5))
                .andExpect(jsonPath("$.data.fees[0].toPay").value(100000))
                .andExpect(jsonPath("$.data.activeAssignees[0].role").value("LEAD"))
                .andExpect(jsonPath("$.data.lastStatusChange.status").value("OPEN"));

        for (Map.Entry<String, String> criterion : Map.of("declarationNumber", "s-78", "blNumber", "9876",
                "containerNumber", "msku 907").entrySet()) {
            mockMvc.perform(as(get("/api/v1/transit/dossiers"), accountant).param(criterion.getKey(), criterion.getValue()))
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].id").value(dossierId));
        }
    }

    // ---------------------------------------------------------------- frais

    @Test
    void feesAreRecordedPaidAndOnlyDeletedWhileUnpaid() throws Exception {
        String dossierId = newDossier("Frais");

        Map<String, Object> other = fee("OTHER", 30000);
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), agent, other)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("feeTypeOther"));
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), agent, fee("HANDLING", -1))
                .andExpect(status().isBadRequest());

        // Le comptable saisit et règle les frais (TRANSIT_FEE_MANAGE) sans pouvoir modifier le reste du dossier.
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant, fee("HANDLING", 450000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.currency").value("XOF"))
                .andExpect(jsonPath("$.data.paymentStatus").value("TO_PAY"))
                .andExpect(jsonPath("$.data.deletable").value(true)));

        Map<String, Object> paid = fee("HANDLING", 450000);
        paid.put("paymentStatus", "PAID");
        paid.put("version", 0);
        write(put("/api/v1/transit/fees/{id}", id), accountant, paid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("paidDate"));
        paid.put("paidDate", "2026-12-02");
        write(put("/api/v1/transit/fees/{id}", id), accountant, paid)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.deletable").value(false));
        mockMvc.perform(as(delete("/api/v1/transit/fees/{id}", id), agent))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("FEE_NOT_DELETABLE"));

        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].amount").value(450000));
    }

    @Test
    void importBadInvoiceSplitsBadAndBscAndTracksTheBesc() throws Exception {
        String dossierId = newDossier("Import BAD / BSC");

        Map<String, Object> missingBad = fee("BAD_INVOICE", 1);
        missingBad.put("bscAmount", 25000);
        write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant, missingBad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("badAmount"));

        Map<String, Object> badBsc = new HashMap<>(Map.of("feeType", "BAD_INVOICE", "badAmount", 450000,
                "bscAmount", 25000));
        String id = idOf(write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant, badBsc)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(475000))
                .andExpect(jsonPath("$.data.badAmount").value(450000))
                .andExpect(jsonPath("$.data.bscAmount").value(25000))
                .andExpect(jsonPath("$.data.bescStatus").value("IN_PROGRESS")));

        badBsc.put("bescStatus", "VALIDATED");
        badBsc.put("version", 0);
        write(put("/api/v1/transit/fees/{id}", id), accountant, badBsc)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bescStatus").value("VALIDATED"))
                .andExpect(jsonPath("$.data.amount").value(475000));

        // Renvoi par la douane, visible avec son motif, puis resoumission une fois complétée.
        String returnPath = "/api/v1/transit/fees/{id}/returns";
        Map<String, Object> bescInProgress = new HashMap<>(badBsc);
        bescInProgress.put("bescStatus", "IN_PROGRESS");
        bescInProgress.put("version", 1);
        write(put("/api/v1/transit/fees/{id}", id), accountant, bescInProgress).andExpect(status().isOk());
        Map<String, Object> customsReturn = Map.of("returnedOn", "2026-12-02", "returnedBy", "CUSTOMS",
                "reason", "Facture commerciale non signée");
        write(post(returnPath, id), accountant, customsReturn)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bescStatus").value("RETURNED"))
                .andExpect(jsonPath("$.data.returns[0].reason").value("Facture commerciale non signée"))
                .andExpect(jsonPath("$.data.returns[0].returnedBy").value("CUSTOMS"))
                .andExpect(jsonPath("$.data.returns[0].resubmittedOn").doesNotExist());
        write(post(returnPath, id), accountant, customsReturn)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BAD_RETURN_NOT_ALLOWED"));
        write(post("/api/v1/transit/fees/{id}/resubmission", id), accountant, Map.of("resubmittedOn", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bescStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.returns[0].resubmittedOn").value("2026-12-03"));
        write(post(returnPath, id), accountant, Map.of("returnedOn", "2026-12-04", "returnedBy", "COSEC",
                "reason", "BESC incomplet"))
                .andExpect(status().isOk());
        mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}/fees", dossierId), accountant))
                .andExpect(jsonPath("$.data[0].bescStatus").value("RETURNED"))
                .andExpect(jsonPath("$.data[0].returns.length()").value(2))
                .andExpect(jsonPath("$.data[0].returns[1].returnedBy").value("COSEC"));

        // À l'export, la facture BAD reste un montant unique, sans BSC ni BESC.
        String exportId = idOf(write(post("/api/v1/transit/dossiers"), agent, Map.of("clientId", client.getId(),
                "dossierType", "EXPORT", "transportMode", "MARITIME", "subject", "Export")));
        Map<String, Object> exportBad = fee("BAD_INVOICE", 300000);
        exportBad.put("bscAmount", 25000);
        write(post("/api/v1/transit/dossiers/{id}/fees", exportId), accountant, exportBad)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(300000))
                .andExpect(jsonPath("$.data.bscAmount").doesNotExist())
                .andExpect(jsonPath("$.data.bescStatus").doesNotExist());
    }

    // ---------------------------------------------------------------- pièces jointes

    @Test
    void attachmentsAreUploadedDownloadedAndRemovedWithTheirElement() throws Exception {
        String dossierId = newDossier("Pièces jointes");
        String blId = idOf(write(post("/api/v1/transit/dossiers/{id}/bills-of-lading", dossierId), agent, bl("MEDU555")));
        String feeId = idOf(write(post("/api/v1/transit/dossiers/{id}/fees", dossierId), agent, fee("PORT_TAX", 1000)));
        byte[] pdf = "%PDF-1.7 facture".getBytes(StandardCharsets.US_ASCII);

        String attachmentId = idOf(mockMvc.perform(as(multipart("/api/v1/transit/bills-of-lading/{id}/attachments", blId)
                        .file(new MockMultipartFile("file", "BL MEDU555.pdf", "application/pdf", pdf)), agent))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fileName").value("BL MEDU555.pdf"))
                .andExpect(jsonPath("$.data.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.data.sizeBytes").value(pdf.length)));
        mockMvc.perform(as(multipart("/api/v1/transit/bills-of-lading/{id}/attachments", blId)
                        .file(new MockMultipartFile("file", "notes.pdf", "application/pdf", "texte".getBytes())), agent))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("file"));

        mockMvc.perform(as(get("/api/v1/transit/bills-of-lading/{id}/attachments", blId), accountant))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(as(get("/api/v1/transit/attachments/{id}/content", attachmentId), accountant))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(content().bytes(pdf));

        // Le comptable joint les justificatifs des frais, pas ceux des BL.
        mockMvc.perform(as(multipart("/api/v1/transit/fees/{id}/attachments", feeId)
                        .file(new MockMultipartFile("file", "quittance.pdf", "application/pdf", pdf)), accountant))
                .andExpect(status().isCreated());
        mockMvc.perform(as(multipart("/api/v1/transit/bills-of-lading/{id}/attachments", blId)
                        .file(new MockMultipartFile("file", "bl.pdf", "application/pdf", pdf)), accountant))
                .andExpect(status().isForbidden());
        // Une pièce ne se supprime que par son propre élément.
        mockMvc.perform(as(delete("/api/v1/transit/fees/{id}/attachments/{a}", feeId, attachmentId), agent))
                .andExpect(status().isNotFound());

        // Retirer le BL emporte ses pièces jointes.
        mockMvc.perform(as(delete("/api/v1/transit/bills-of-lading/{id}", blId), agent)).andExpect(status().isNoContent());
        mockMvc.perform(as(get("/api/v1/transit/attachments/{id}/content", attachmentId), agent))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("select count(*) from document_attachment_content", Long.class))
                .isEqualTo(1L);
    }

    // ---------------------------------------------------------------- outils

    private String newDossier(String subject) throws Exception {
        return newDossier(subject, "MARITIME");
    }

    private String newDossier(String subject, String transportMode) throws Exception {
        return idOf(write(post("/api/v1/transit/dossiers"), agent, Map.of("clientId", client.getId(),
                "dossierType", "IMPORT", "transportMode", transportMode, "subject", subject)));
    }

    private void advance(String dossierId, String... statuses) throws Exception {
        for (String status : statuses) {
            int version = JsonPath.read(dossier(dossierId).andReturn().getResponse().getContentAsString(), "$.data.version");
            write(patch("/api/v1/transit/dossiers/{id}/status", dossierId), manager,
                    Map.of("status", status, "version", version)).andExpect(status().isOk());
        }
    }

    private ResultActions dossier(String id) throws Exception {
        return mockMvc.perform(as(get("/api/v1/transit/dossiers/{id}", id), accountant));
    }

    private ResultActions assign(String bearer, String dossierId, User user, String role) throws Exception {
        return write(post("/api/v1/transit/dossiers/{id}/assignments", dossierId), bearer,
                Map.of("userId", user.getId(), "role", role));
    }

    private static Map<String, Object> declaration(String number, String office) {
        return new HashMap<>(Map.of("declarationNumber", number, "customsOffice", office));
    }

    private static Map<String, Object> bl(String number) {
        return new HashMap<>(Map.of("blNumber", number, "blType", "ORIGINAL", "shippingCompany", "MSC"));
    }

    private static Map<String, Object> awb(String number) {
        return new HashMap<>(Map.of("awbNumber", number, "awbType", "MASTER", "airline", "Air France",
                "flightNumber", "af 718", "airportOfDeparture", "CDG", "airportOfDestination", "DSS",
                "packageCount", 12, "grossWeightKg", 350.5, "chargeableWeightKg", 420));
    }

    private static Map<String, Object> fee(String type, Number amount) {
        return new HashMap<>(Map.of("feeType", type, "amount", amount, "feeDate", "2026-12-01"));
    }

    private static Map<String, Object> container(String number, String type, Integer size) {
        Map<String, Object> body = new HashMap<>();
        body.put("containerNumber", number);
        body.put("containerType", type);
        body.put("sizeFeet", size);
        body.put("sealNumber", "sl-001");
        body.put("packageCount", 400);
        return body;
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String bearer, Map<String, ?> body) throws Exception {
        return mockMvc.perform(as(request, bearer).contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String bearer) {
        return request.header(HttpHeaders.AUTHORIZATION, bearer);
    }

    private static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    }
}
