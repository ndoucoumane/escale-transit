package com.escale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.escale.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** La documentation OpenAPI est complète et cohérente avec les endpoints réellement exposés. */
class OpenApiDocumentationIntegrationTest extends AbstractIntegrationTest {

    private static final Set<String> PUBLIC_OPERATIONS = Set.of(
            "post /api/v1/auth/login", "post /api/v1/auth/refresh", "post /api/v1/auth/logout");

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyOperationIsDocumentedWithSummaryTagsSecurityAndErrors() throws Exception {
        JsonNode doc = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andReturn().getResponse().getContentAsString());
        assertThat(doc.at("/components/schemas/Problem/properties/errorCode").isMissingNode()).isFalse();
        assertThat(doc.at("/components/securitySchemes/bearer-jwt/scheme").asText()).isEqualTo("bearer");

        List<String> defects = new ArrayList<>();
        int operations = 0;
        for (Iterator<Map.Entry<String, JsonNode>> paths = doc.get("paths").fields(); paths.hasNext(); ) {
            Map.Entry<String, JsonNode> path = paths.next();
            for (Iterator<Map.Entry<String, JsonNode>> ops = path.getValue().fields(); ops.hasNext(); ) {
                Map.Entry<String, JsonNode> op = ops.next();
                String id = op.getKey() + " " + path.getKey();
                JsonNode operation = op.getValue();
                operations++;
                boolean isPublic = PUBLIC_OPERATIONS.contains(id);
                if (operation.path("summary").asText().isBlank()) {
                    defects.add(id + " : résumé manquant");
                }
                if (operation.path("tags").isEmpty()) {
                    defects.add(id + " : aucun tag");
                }
                if (!operation.path("responses").has("401") || !operation.path("responses").has("500")) {
                    defects.add(id + " : réponses d'erreur standard manquantes");
                }
                boolean explicitlyPublic = operation.has("security") && operation.get("security").isEmpty();
                if (isPublic != explicitlyPublic) {
                    defects.add(id + " : exigence d'authentification mal documentée");
                }
                if (!isPublic && !operation.path("responses").has("403")) {
                    defects.add(id + " : réponse 403 manquante");
                }
            }
        }
        assertThat(defects).isEmpty();
        assertThat(operations).isEqualTo(apiEndpointCount());
    }

    private int apiEndpointCount() {
        int count = 0;
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            long apiPatterns = info.getPatternValues().stream().filter(pattern -> pattern.startsWith("/api/")).count();
            count += (int) apiPatterns * info.getMethodsCondition().getMethods().size();
        }
        return count;
    }
}
