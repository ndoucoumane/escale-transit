package com.escale.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Reprise de données de V4 sur une base existante : l'agent principal saisi au LOT 4
 * (transit_dossier.assigned_user_id) doit devenir une affectation LEAD active.
 */
@Testcontainers
class LeadAssignmentBackfillMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Test
    void existingLeadAgentsBecomeActiveLeadAssignments() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Flyway.configure().dataSource(dataSource).target("3").load().migrate();
        UUID agent = UUID.randomUUID();
        UUID client = UUID.randomUUID();
        UUID withLead = UUID.randomUUID();
        UUID withoutLead = UUID.randomUUID();
        jdbc.update("""
                insert into app_user (id, email, first_name, last_name, password_hash, password_changed_at, created_at, updated_at)
                values (?, 'awa@escale.test', 'Awa', 'Diop', 'x', now(), now(), now())""", agent);
        jdbc.update("""
                insert into client (id, code, company_name, client_type, country_code, created_at, updated_at)
                values (?, 'CLI-00001', 'Client', 'COMPANY', 'SN', now(), now())""", client);
        jdbc.update("""
                insert into transit_dossier (id, dossier_number, client_id, dossier_type, transport_mode, subject, status,
                                             assigned_user_id, created_at, updated_at)
                values (?, 'ESC-2026-00001', ?, 'IMPORT', 'MARITIME', 'Avec agent', 'OPEN', ?, '2026-12-01T08:00:00Z', now()),
                       (?, 'ESC-2026-00002', ?, 'IMPORT', 'MARITIME', 'Sans agent', 'OPEN', null, now(), now())""",
                withLead, client, agent, withoutLead, client);

        Flyway.configure().dataSource(dataSource).load().migrate();

        Map<String, Object> assignment = jdbc.queryForMap(
                "select user_id, role_in_dossier, unassigned_at, assigned_at from dossier_assignment where dossier_id = ?", withLead);
        assertThat(assignment.get("user_id")).isEqualTo(agent);
        assertThat(assignment.get("role_in_dossier")).isEqualTo("LEAD");
        assertThat(assignment.get("unassigned_at")).isNull();
        assertThat(assignment.get("assigned_at").toString()).startsWith("2026-12-01");
        assertThat(jdbc.queryForObject("select count(*) from dossier_assignment where dossier_id = ?", Integer.class, withoutLead))
                .isZero();
    }
}
