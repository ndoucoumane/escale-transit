package com.escale.common.response;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

@JsonTest
class ApiResponseTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void successCarriesMessageDataAndTimestamp() {
        ApiResponse<String> response = ApiResponse.success("Dossier créé avec succès", "ESC-2026-00001");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Dossier créé avec succès");
        assertThat(response.data()).isEqualTo("ESC-2026-00001");
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    void serializesEveryFieldWithIsoUtcTimestamp() throws Exception {
        JsonNode json = objectMapper.valueToTree(ApiResponse.success("ok"));

        assertThat(json.has("message")).as("les champs null restent présents").isTrue();
        assertThat(json.get("message").isNull()).isTrue();
        assertThat(json.get("timestamp").isTextual()).isTrue();
        assertThat(json.get("timestamp").asText()).matches("\\d{4}-\\d{2}-\\d{2}T.+Z");
    }
}
