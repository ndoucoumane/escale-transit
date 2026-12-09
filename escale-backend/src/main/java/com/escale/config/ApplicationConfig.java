package com.escale.config;

import java.time.Clock;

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
     * Horloge UTC injectée partout où l'on a besoin de l'instant courant,
     * afin de rendre les dates déterministes dans les tests.
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
