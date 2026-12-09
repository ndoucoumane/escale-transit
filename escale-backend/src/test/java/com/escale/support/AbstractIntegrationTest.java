package com.escale.support;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base des tests d'intégration : contexte Spring complet sur un PostgreSQL réel (Testcontainers),
 * migrations Flyway exécutées et validation du mapping JPA par Hibernate ({@code ddl-auto=validate}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestContainerConfig.class)
public abstract class AbstractIntegrationTest {
}
