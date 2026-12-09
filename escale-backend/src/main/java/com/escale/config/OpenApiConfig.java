package com.escale.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearer-jwt";

    @Bean
    public OpenAPI escaleOpenApi(@Value("${spring.application.name}") String applicationName) {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Jeton obtenu via POST /api/v1/auth/login. Chaque opération exige en plus une permission précise.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .info(new Info()
                .title("ESCALE API")
                .version("v1")
                .description("""
                        API de gestion des dossiers de transit, documents et stocks (%s).
                        Les erreurs sont renvoyées au format RFC 9457 (application/problem+json) \
                        enrichi des champs `errorCode`, `timestamp` et `path`.""".formatted(applicationName)));
    }
}
