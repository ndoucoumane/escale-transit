package com.escale.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Connexion via l'API réelle pour obtenir des jetons authentiques. */
@Component
public class AuthTestClient {

    public static final String REFRESH_COOKIE = "escale_refresh_token";

    private final ObjectMapper objectMapper;

    public AuthTestClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Tokens login(MockMvc mockMvc, String email) throws Exception {
        return login(mockMvc, email, TestDataFactory.DEFAULT_PASSWORD);
    }

    public Tokens login(MockMvc mockMvc, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return tokensFrom(result);
    }

    public Tokens tokensFrom(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new Tokens(body.at("/data/accessToken").asText(), result.getResponse().getCookie(REFRESH_COOKIE));
    }

    public String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    public record Tokens(String accessToken, Cookie refreshCookie) {

        public String bearer() {
            return "Bearer " + accessToken;
        }
    }

    private record Credentials(String email, String password) {
    }
}
