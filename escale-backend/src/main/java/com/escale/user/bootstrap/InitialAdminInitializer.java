package com.escale.user.bootstrap;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.escale.common.exception.ValidationException;
import com.escale.role.RoleCodes;
import com.escale.role.entity.Role;
import com.escale.role.repository.RoleRepository;
import com.escale.user.entity.User;
import com.escale.user.repository.UserRepository;
import com.escale.user.service.EmailNormalizer;
import com.escale.user.service.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée le premier administrateur sur une base vide. Aucun compte par défaut n'est livré dans les
 * migrations : il n'existe donc jamais de mot de passe connu à l'avance.
 */
@Component
@EnableConfigurationProperties(BootstrapAdminProperties.class)
public class InitialAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminInitializer.class);

    private final BootstrapAdminProperties properties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final Clock clock;

    public InitialAdminInitializer(BootstrapAdminProperties properties, UserRepository userRepository,
                                   RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                                   PasswordPolicy passwordPolicy, Clock clock) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            if (properties.isConfigured()) {
                log.warn("ESCALE_BOOTSTRAP_ADMIN_* est défini alors que des utilisateurs existent : ignoré. "
                        + "Retirez ces variables de l'environnement.");
            }
            return;
        }
        if (!properties.isConfigured()) {
            log.warn("Aucun utilisateur en base. Définissez ESCALE_BOOTSTRAP_ADMIN_EMAIL et "
                    + "ESCALE_BOOTSTRAP_ADMIN_PASSWORD pour créer le premier administrateur.");
            return;
        }
        String email = EmailNormalizer.normalize(properties.email());
        try {
            passwordPolicy.validate(properties.password(), email, "password");
        } catch (ValidationException ex) {
            // Erreur de configuration : on refuse de démarrer avec un message explicite.
            throw new IllegalStateException("ESCALE_BOOTSTRAP_ADMIN_PASSWORD refusé : " + ex.getMessage(), ex);
        }
        Role admin = roleRepository.findByCode(RoleCodes.ADMIN)
                .orElseThrow(() -> new IllegalStateException("Rôle ADMIN absent : migrations incomplètes"));

        Instant now = clock.instant();
        User user = User.create(email, properties.firstName(), properties.lastName(), null,
                passwordEncoder.encode(properties.password()), now);
        user.replaceRoles(List.of(admin), null, now);
        userRepository.save(user);
        log.warn("Administrateur initial créé ({}). Retirez ESCALE_BOOTSTRAP_ADMIN_PASSWORD de l'environnement.", email);
    }
}
