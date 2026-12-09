package com.escale.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;

import com.escale.role.repository.RoleRepository;
import com.escale.support.AbstractIntegrationTest;
import com.escale.user.bootstrap.BootstrapAdminProperties;
import com.escale.user.bootstrap.InitialAdminInitializer;
import com.escale.user.repository.UserRepository;
import com.escale.user.service.PasswordPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class InitialAdminInitializerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private PasswordPolicy passwordPolicy;
    @Autowired
    private Clock clock;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void createsFirstAdminOnEmptyDatabaseOnlyOnce() throws Exception {
        run(initializer("Premier.Admin@Escale.test", "Bootstrap-Secret-2026"));

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(userRepository.findRoleCodes(userRepository.findByEmail("premier.admin@escale.test").orElseThrow().getId()))
                .containsExactly("ADMIN");
        auth.login(mockMvc, "premier.admin@escale.test", "Bootstrap-Secret-2026");

        run(initializer("autre@escale.test", "Bootstrap-Secret-2026"));
        assertThat(userRepository.count()).as("ignoré dès qu'un utilisateur existe").isEqualTo(1);
    }

    @Test
    void doesNothingWithoutConfigurationAndRejectsWeakPassword() throws Exception {
        run(initializer(null, null));
        assertThat(userRepository.count()).isZero();

        assertThatThrownBy(() -> run(initializer("admin@escale.test", "admin")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("ESCALE_BOOTSTRAP_ADMIN_PASSWORD refusé");
    }

    /** Même frontière transactionnelle que le bean réel (@Transactional sur run). */
    private void run(InitialAdminInitializer initializer) {
        transactionTemplate.executeWithoutResult(status -> initializer.run(null));
    }

    private InitialAdminInitializer initializer(String email, String password) {
        return new InitialAdminInitializer(new BootstrapAdminProperties(email, password, "Administrateur", "ESCALE"),
                userRepository, roleRepository, passwordEncoder, passwordPolicy, clock);
    }
}
