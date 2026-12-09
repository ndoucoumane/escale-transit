package com.escale.support;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base des tests d'intégration : contexte Spring complet sur un PostgreSQL réel (Testcontainers),
 * migrations Flyway exécutées et validation du mapping JPA par Hibernate ({@code ddl-auto=validate}).
 * Chaque test part d'une base sans utilisateur et d'une horloge recalée sur l'instant réel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({PostgresTestContainerConfig.class, TestDataFactory.class, AuthTestClient.class})
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected TestDataFactory data;

    @Autowired
    protected AuthTestClient auth;

    @Autowired
    protected MutableClock clock;

    @BeforeEach
    void resetState() {
        clock.setInstant(Instant.now());
        data.resetDatabase();
    }
}
