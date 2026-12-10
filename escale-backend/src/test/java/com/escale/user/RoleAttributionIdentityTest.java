package com.escale.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.escale.role.entity.Role;
import com.escale.support.TestEntities;
import com.escale.user.entity.User;
import com.escale.user.entity.UserRole;
import org.junit.jupiter.api.Test;

/** Le remplacement des rôles conserve la traçabilité des attributions inchangées. */
class RoleAttributionIdentityTest {

    @Test
    void unchangedAttributionsKeepTheirOriginalDateAndAuthor() {
        Role agent = TestEntities.role("TRANSIT_AGENT", true);
        Role keeper = TestEntities.role("WAREHOUSE_KEEPER", true);
        Role accountant = TestEntities.role("ACCOUNTANT", true);
        UUID firstAdmin = UUID.randomUUID();
        User user = TestEntities.user("awa@escale.test");
        user.replaceRoles(List.of(agent, keeper), firstAdmin, TestEntities.NOW);

        Instant later = TestEntities.NOW.plusSeconds(3600);
        user.replaceRoles(List.of(agent, accountant), UUID.randomUUID(), later);

        assertThat(user.roleCodes()).containsExactlyInAnyOrder("TRANSIT_AGENT", "ACCOUNTANT");
        UserRole kept = user.getUserRoles().stream().filter(ur -> ur.getRole() == agent).findFirst().orElseThrow();
        assertThat(kept.getAssignedAt()).isEqualTo(TestEntities.NOW);
        assertThat(kept.getAssignedBy()).isEqualTo(firstAdmin);
        UserRole added = user.getUserRoles().stream().filter(ur -> ur.getRole() == accountant).findFirst().orElseThrow();
        assertThat(added.getAssignedAt()).isEqualTo(later);
    }
}
