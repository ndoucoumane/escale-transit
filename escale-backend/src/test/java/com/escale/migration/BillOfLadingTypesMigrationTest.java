package com.escale.migration;

import static org.assertj.core.api.Assertions.assertThat;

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
 * Reprise de données de V15 : les BL master, house et autre deviennent des BL originaux, sauf un « autre »
 * précisé comme Sea Waybill ; les frais existants restent sans détail BAD / BSC.
 */
@Testcontainers
class BillOfLadingTypesMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Test
    void existingBillsOfLadingTakeEscaleTypes() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Flyway.configure().dataSource(dataSource).target("14").load().migrate();
        UUID client = UUID.randomUUID();
        UUID dossier = UUID.randomUUID();
        jdbc.update("""
                insert into client (id, code, company_name, client_type, country_code, created_at, updated_at)
                values (?, 'CLI-00001', 'Client', 'COMPANY', 'SN', now(), now())""", client);
        jdbc.update("""
                insert into transit_dossier (id, dossier_number, client_id, dossier_type, transport_mode, subject, status,
                                             created_at, updated_at)
                values (?, 'ESC-2026-00001', ?, 'IMPORT', 'MARITIME', 'Import', 'OPEN', now(), now())""", dossier, client);
        insertBl(jdbc, dossier, "BL-MASTER", "MASTER", null);
        insertBl(jdbc, dossier, "BL-HOUSE", "HOUSE", null);
        insertBl(jdbc, dossier, "BL-SWB", "OTHER", "Sea   Way-bill");
        insertBl(jdbc, dossier, "BL-AUTRE", "OTHER", "Express release");
        jdbc.update("""
                insert into dossier_fee (id, dossier_id, fee_type, amount, currency, payment_status, created_at, updated_at)
                values (?, ?, 'BAD_INVOICE', 450000, 'XOF', 'TO_PAY', now(), now())""", UUID.randomUUID(), dossier);

        Flyway.configure().dataSource(dataSource).load().migrate();

        assertThat(typeOf(jdbc, "BL-MASTER")).isEqualTo("ORIGINAL");
        assertThat(typeOf(jdbc, "BL-HOUSE")).isEqualTo("ORIGINAL");
        assertThat(typeOf(jdbc, "BL-SWB")).isEqualTo("SEAWAY_BILL");
        assertThat(typeOf(jdbc, "BL-AUTRE")).isEqualTo("ORIGINAL");
        assertThat(jdbc.queryForObject(
                "select count(*) from dossier_fee where bad_amount is null and bsc_amount is null and besc_status is null",
                Integer.class)).isEqualTo(1);
    }

    private static void insertBl(JdbcTemplate jdbc, UUID dossier, String number, String type, String precision) {
        jdbc.update("""
                insert into bill_of_lading (id, dossier_id, bl_number, bl_type, bl_type_other, created_at, updated_at)
                values (?, ?, ?, ?, ?, now(), now())""", UUID.randomUUID(), dossier, number, type, precision);
    }

    private static String typeOf(JdbcTemplate jdbc, String number) {
        return jdbc.queryForObject("select bl_type from bill_of_lading where bl_number = ?", String.class, number);
    }
}
