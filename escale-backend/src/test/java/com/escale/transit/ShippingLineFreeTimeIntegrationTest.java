package com.escale.transit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import com.escale.support.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Grille de franchise : gérée par les responsables, consultée par tous les profils du transit. */
class ShippingLineFreeTimeIntegrationTest extends AbstractIntegrationTest {

    private static final String GRID = "/api/v1/transit/free-time-grid";

    private String agent;
    private String manager;

    @BeforeEach
    void setUpUsers() throws Exception {
        data.user("awa@escale.test", "TRANSIT_AGENT");
        data.user("manager@escale.test", "TRANSIT_MANAGER");
        agent = auth.login(mockMvc, "awa@escale.test").bearer();
        manager = auth.login(mockMvc, "manager@escale.test").bearer();
    }

    @Test
    void managerMaintainsTheGridAndAgentsReadIt() throws Exception {
        write(post(GRID), agent, line("MSC", 10)).andExpect(status().isForbidden());

        String msc = JsonPath.read(write(post(GRID), manager, line("  MSC  ", 10))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.shippingLine").value("MSC"))
                .andExpect(jsonPath("$.data.demurrageDailyRate").value(25000))
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        write(post(GRID), manager, line("msc", 7))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
        write(post(GRID), manager, line("CMA CGM", 14)).andExpect(status().isCreated());

        mockMvc.perform(get(GRID).header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].shippingLine").value(org.hamcrest.Matchers.contains("CMA CGM", "MSC")));

        Map<String, Object> update = line("MSC", 12);
        write(put(GRID + "/{id}", msc), manager, update)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("version"));
        update.put("version", 0);
        write(put(GRID + "/{id}", msc), manager, update)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.demurrageFreeDays").value(12));
        write(put(GRID + "/{id}", msc), manager, update)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONCURRENT_MODIFICATION"));

        mockMvc.perform(delete(GRID + "/{id}", msc).header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(GRID + "/{id}", msc).header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(GRID).header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void freeDaysAreRequiredAndBounded() throws Exception {
        Map<String, Object> body = line("Maersk", 400);
        write(post(GRID), manager, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("demurrageFreeDays"));
        body.put("demurrageFreeDays", null);
        write(post(GRID), manager, body).andExpect(status().isBadRequest());
    }

    private static Map<String, Object> line(String name, int demurrageDays) {
        Map<String, Object> body = new HashMap<>();
        body.put("shippingLine", name);
        body.put("demurrageFreeDays", demurrageDays);
        body.put("demurrageDailyRate", 25000);
        body.put("detentionFreeDays", 7);
        body.put("detentionDailyRate", 15000);
        return body;
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String bearer, Map<String, ?> body) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(auth.json(body)));
    }
}
