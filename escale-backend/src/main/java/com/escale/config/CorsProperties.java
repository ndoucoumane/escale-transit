package com.escale.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paramètres CORS, alimentés par {@code escale.cors.*}.
 * Une liste d'origines vide désactive toute requête cross-origin.
 */
@ConfigurationProperties(prefix = "escale.cors")
public record CorsProperties(
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue({"GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"}) List<String> allowedMethods,
        @DefaultValue({"Authorization", "Content-Type"}) List<String> allowedHeaders,
        @DefaultValue List<String> exposedHeaders,
        @DefaultValue("true") boolean allowCredentials,
        @DefaultValue("3600") long maxAge) {

    public CorsProperties {
        allowedOrigins = sanitize(allowedOrigins);
        allowedMethods = sanitize(allowedMethods);
        allowedHeaders = sanitize(allowedHeaders);
        exposedHeaders = sanitize(exposedHeaders);
        if (allowCredentials && allowedOrigins.contains("*")) {
            throw new IllegalStateException(
                    "escale.cors.allowed-origins ne peut pas contenir '*' lorsque allow-credentials est actif");
        }
    }

    private static List<String> sanitize(List<String> values) {
        return values == null ? List.of() : values.stream().map(String::trim).filter(v -> !v.isEmpty()).toList();
    }
}
