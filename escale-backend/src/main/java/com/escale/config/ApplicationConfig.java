package com.escale.config;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Beans transverses de l'application.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class ApplicationConfig {

    /**
     * Horloge UTC injectée partout où l'on a besoin de l'instant courant, afin de rendre les dates
     * déterministes dans les tests. Elle est tronquée à la microseconde, précision de PostgreSQL
     * ({@code timestamptz}) : un instant renvoyé par l'API est identique à celui relu ensuite.
     */
    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    /**
     * Fuseau métier de la compagnie : année de numérotation des dossiers, bornes des recherches par date,
     * « aujourd'hui » pour les règles de dates. Les instants restent stockés et échangés en UTC.
     */
    @Bean
    public ZoneId businessZone(@Value("${escale.business.time-zone:Africa/Dakar}") String zone) {
        return ZoneId.of(zone);
    }
}
