package com.escale.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.escale.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Vérification systématique du contrôle d'accès, sur la chaîne de sécurité réelle.
 */
class SecurityMatrixIntegrationTest extends AbstractIntegrationTest {

    private static final Set<String> PUBLIC_ENDPOINTS = Set.of(
            "POST /api/v1/auth/login", "POST /api/v1/auth/refresh", "POST /api/v1/auth/logout");
    private static final String ID = UUID.randomUUID().toString();

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    private final Map<String, String> bearers = new HashMap<>();

    @BeforeEach
    void users() throws Exception {
        for (String role : List.of("ADMIN", "TRANSIT_MANAGER", "TRANSIT_AGENT", "ACCOUNTANT", "WAREHOUSE_KEEPER")) {
            String email = role.toLowerCase().replace('_', '.') + "@escale.test";
            data.user(email, role);
            bearers.put(role, auth.login(mockMvc, email).bearer());
        }
    }

    /**
     * Balayage de tous les endpoints déclarés : sans jeton, tout ce qui n'est pas explicitement public
     * répond 401. Un endpoint ajouté demain est couvert d'office.
     */
    @Test
    void everyApiEndpointRequiresAuthentication() throws Exception {
        List<String> exposed = new ArrayList<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/")) {
                    continue;
                }
                for (RequestMethod method : info.getMethodsCondition().getMethods()) {
                    String endpoint = method.name() + " " + pattern;
                    if (PUBLIC_ENDPOINTS.contains(endpoint)) {
                        continue;
                    }
                    int status = mockMvc.perform(request(HttpMethod.valueOf(method.name()), concrete(pattern))
                                    .contentType(MediaType.APPLICATION_JSON).content("{}"))
                            .andReturn().getResponse().getStatus();
                    if (status != 401) {
                        exposed.add(endpoint + " -> " + status);
                    }
                }
            }
        }
        assertThat(exposed).as("endpoints accessibles sans authentification").isEmpty();
        assertThat(handlerMapping.getHandlerMethods()).hasSizeGreaterThan(50);
    }

    /**
     * Opérations sensibles : refusées (403) aux rôles non habilités,
     * (les corps sont valides : Spring valide la requête avant d'évaluer {@code @PreAuthorize}), autorisées à ADMIN (qui passe le
     * contrôle d'accès : la réponse est alors fonctionnelle, 2xx ou 4xx métier, jamais 401/403).
     */
    @ParameterizedTest(name = "{0} {1} interdit à {3}")
    @MethodSource("restrictedOperations")
    void restrictedOperationsAreForbiddenToUnauthorizedRoles(HttpMethod method, String path, String body,
                                                             List<String> forbiddenRoles) throws Exception {
        for (String role : forbiddenRoles) {
            int status = mockMvc.perform(withBody(request(method, path), body)
                    .header(HttpHeaders.AUTHORIZATION, bearers.get(role))).andReturn().getResponse().getStatus();
            assertThat(status).as("%s %s pour %s", method, path, role).isEqualTo(403);
        }
        int adminStatus = mockMvc.perform(withBody(request(method, path), body)
                .header(HttpHeaders.AUTHORIZATION, bearers.get("ADMIN"))).andReturn().getResponse().getStatus();
        assertThat(adminStatus).as("%s %s pour ADMIN", method, path).isNotIn(401, 403);
    }

    static Stream<Arguments> restrictedOperations() {
        List<String> nonAdmins = List.of("TRANSIT_MANAGER", "TRANSIT_AGENT", "ACCOUNTANT", "WAREHOUSE_KEEPER");
        List<String> operationalStaff = List.of("TRANSIT_AGENT", "ACCOUNTANT", "WAREHOUSE_KEEPER");
        List<String> readOnly = List.of("ACCOUNTANT", "WAREHOUSE_KEEPER");
        String user = """
                {"email":"nouveau@escale.test","firstName":"A","lastName":"B","password":"Mot-De-Passe-Solide-1"}""";
        String userUpdate = """
                {"email":"nouveau@escale.test","firstName":"A","lastName":"B"}""";
        String role = """
                {"code":"NOUVEAU","name":"Nouveau","permissionCodes":[]}""";
        String roleUpdate = """
                {"name":"Nouveau"}""";
        String client = """
                {"companyName":"Client","clientType":"COMPANY","countryCode":"SN"}""";
        String clientUpdate = """
                {"companyName":"Client","clientType":"COMPANY","countryCode":"SN","version":0}""";
        String contact = """
                {"firstName":"A","lastName":"B","email":"a@b.sn"}""";
        String dossier = """
                {"clientId":"%s","dossierType":"IMPORT","transportMode":"MARITIME","subject":"Objet"}""".formatted(ID);
        String dossierUpdate = """
                {"clientId":"%s","dossierType":"IMPORT","transportMode":"MARITIME","subject":"Objet","version":0}"""
                .formatted(ID);
        String freeTime = """
                {"shippingLine":"MSC","demurrageFreeDays":10,"detentionFreeDays":7,"version":0}""";
        String status = """
                {"status":"OPEN","version":0}""";
        String declaration = """
                {"declarationNumber":"D-1","customsOffice":"Dakar"}""";
        String declarationUpdate = """
                {"declarationNumber":"D-1","customsOffice":"Dakar","customsStatus":"DRAFT","version":0}""";
        String bl = """
                {"blNumber":"MEDU1","blType":"ORIGINAL","version":0}""";
        String badReturn = """
                {"returnedOn":"2026-12-01","returnedBy":"CUSTOMS","reason":"Manque"}""";
        String resubmission = """
                {"resubmittedOn":"2026-12-02"}""";
        String awb = """
                {"awbNumber":"057-12345675","awbType":"MASTER","version":0}""";
        String container = """
                {"containerNumber":"CSQU3054383","containerType":"DRY","sizeFeet":20}""";
        String fee = """
                {"feeType":"PORT_TAX","amount":1000,"version":0}""";
        String assignment = """
                {"userId":"%s","role":"LEAD"}""".formatted(ID);
        String base = "/api/v1/";
        return Stream.of(
                // Administration des comptes et des droits : ADMIN uniquement.
                Arguments.of(HttpMethod.POST, base + "users", user, nonAdmins),
                Arguments.of(HttpMethod.PUT, base + "users/" + ID, userUpdate, nonAdmins),
                Arguments.of(HttpMethod.PATCH, base + "users/" + ID + "/disable", null, nonAdmins),
                Arguments.of(HttpMethod.PATCH, base + "users/" + ID + "/enable", null, nonAdmins),
                Arguments.of(HttpMethod.PUT, base + "users/" + ID + "/roles", "{\"roleCodes\":[]}", nonAdmins),
                Arguments.of(HttpMethod.PUT, base + "users/" + ID + "/password", "{\"newPassword\":\"Mot-De-Passe-Solide-1\"}", nonAdmins),
                Arguments.of(HttpMethod.POST, base + "roles", role, nonAdmins),
                Arguments.of(HttpMethod.PUT, base + "roles/" + ID, roleUpdate, nonAdmins),
                Arguments.of(HttpMethod.PUT, base + "roles/" + ID + "/permissions", "{\"permissionCodes\":[]}", nonAdmins),
                Arguments.of(HttpMethod.DELETE, base + "roles/" + ID, null, nonAdmins),
                Arguments.of(HttpMethod.GET, base + "users", null, operationalStaff),
                Arguments.of(HttpMethod.GET, base + "roles", null, operationalStaff),
                Arguments.of(HttpMethod.GET, base + "permissions", null, operationalStaff),
                // Décisions de responsable.
                Arguments.of(HttpMethod.PATCH, base + "clients/" + ID + "/deactivate", null, operationalStaff),
                Arguments.of(HttpMethod.PATCH, base + "clients/" + ID + "/activate", null, operationalStaff),
                Arguments.of(HttpMethod.PATCH, base + "transit/dossiers/" + ID + "/archive", null, operationalStaff),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/assignments", assignment, operationalStaff),
                Arguments.of(HttpMethod.DELETE, base + "transit/dossiers/" + ID + "/assignments/" + ID, null, operationalStaff),
                Arguments.of(HttpMethod.POST, base + "transit/free-time-grid", freeTime, operationalStaff),
                Arguments.of(HttpMethod.PUT, base + "transit/free-time-grid/" + ID, freeTime, operationalStaff),
                Arguments.of(HttpMethod.DELETE, base + "transit/free-time-grid/" + ID, null, operationalStaff),
                // Écritures interdites aux profils en lecture seule.
                Arguments.of(HttpMethod.POST, base + "clients", client, readOnly),
                Arguments.of(HttpMethod.PUT, base + "clients/" + ID, clientUpdate, readOnly),
                Arguments.of(HttpMethod.POST, base + "clients/" + ID + "/contacts", contact, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "clients/" + ID + "/contacts/" + ID, null, readOnly),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers", dossier, readOnly),
                Arguments.of(HttpMethod.PUT, base + "transit/dossiers/" + ID, dossierUpdate, readOnly),
                Arguments.of(HttpMethod.PATCH, base + "transit/dossiers/" + ID + "/status", status, readOnly),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/declarations", declaration, readOnly),
                Arguments.of(HttpMethod.PUT, base + "transit/declarations/" + ID, declarationUpdate, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/declarations/" + ID, null, readOnly),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/bills-of-lading", bl, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/bills-of-lading/" + ID, null, readOnly),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/air-waybills", awb, readOnly),
                Arguments.of(HttpMethod.PUT, base + "transit/air-waybills/" + ID, awb, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/air-waybills/" + ID, null, readOnly),
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/containers", container, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/dossiers/" + ID + "/containers/" + ID, null, readOnly),
                // Frais : le comptable les gère, le magasinier les consulte seulement.
                Arguments.of(HttpMethod.POST, base + "transit/dossiers/" + ID + "/fees", fee, List.of("WAREHOUSE_KEEPER")),
                Arguments.of(HttpMethod.PUT, base + "transit/fees/" + ID, fee, List.of("WAREHOUSE_KEEPER")),
                Arguments.of(HttpMethod.DELETE, base + "transit/fees/" + ID, null, List.of("WAREHOUSE_KEEPER")),
                Arguments.of(HttpMethod.POST, base + "transit/fees/" + ID + "/returns", badReturn,
                        List.of("WAREHOUSE_KEEPER")),
                Arguments.of(HttpMethod.POST, base + "transit/fees/" + ID + "/resubmission", resubmission,
                        List.of("WAREHOUSE_KEEPER")),
                // Pièces jointes : mêmes droits que l'élément auquel elles appartiennent.
                Arguments.of(HttpMethod.DELETE, base + "transit/declarations/" + ID + "/attachments/" + ID, null, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/bills-of-lading/" + ID + "/attachments/" + ID, null, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/air-waybills/" + ID + "/attachments/" + ID, null, readOnly),
                Arguments.of(HttpMethod.DELETE, base + "transit/fees/" + ID + "/attachments/" + ID, null,
                        List.of("WAREHOUSE_KEEPER")));
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String body) {
        return body == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String concrete(String pattern) {
        return pattern.replaceAll("\\{[^}]+}", ID);
    }
}
