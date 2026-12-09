package com.escale.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import com.escale.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Cohérence entre le code et les données de référence posées par les migrations. */
class IdentityReferenceDataIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void everyPermissionConstantExistsInDatabase() {
        List<String> constants = Arrays.stream(Permissions.class.getDeclaredFields())
                .filter(field -> Modifier.isStatic(field.getModifiers()) && field.getType() == String.class)
                .map(IdentityReferenceDataIntegrationTest::constantValue)
                .toList();
        List<String> inDatabase = jdbcTemplate.queryForList("select code from permission", String.class);

        assertThat(inDatabase).containsExactlyInAnyOrderElementsOf(constants);
    }

    @Test
    void adminRoleHoldsEveryPermission() {
        Integer missing = jdbcTemplate.queryForObject("""
                select count(*) from permission p where not exists (
                    select 1 from role_permission rp join role r on r.id = rp.role_id
                    where r.code = 'ADMIN' and rp.permission_id = p.id)""", Integer.class);
        assertThat(missing).isZero();
    }

    @Test
    void databaseEnforcesIdentityInvariants() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into app_user (id, email, first_name, last_name, password_hash, password_changed_at, created_at, updated_at)
                values (gen_random_uuid(), 'UPPER@escale.test', 'A', 'B', 'x', now(), now(), now())"""))
                .as("email non normalisé")
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into role (id, code, name, created_at, updated_at) values (gen_random_uuid(), 'bad code', 'x', now(), now())"))
                .as("code de rôle mal formé")
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static String constantValue(Field field) {
        try {
            return (String) field.get(null);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
