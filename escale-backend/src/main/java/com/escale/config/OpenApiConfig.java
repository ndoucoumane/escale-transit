package com.escale.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    public OpenAPI escaleOpenApi(@Value("${spring.application.name}") String applicationName) {
        return new OpenAPI().info(new Info()
                .title("ESCALE API")
                .version("v1")
                .description("""
                        API de gestion des dossiers de transit, documents et stocks (%s).
                        Les erreurs sont renvoyées au format RFC 9457 (application/problem+json) \
                        enrichi des champs `errorCode`, `timestamp` et `path`.""".formatted(applicationName)));
    }
}
