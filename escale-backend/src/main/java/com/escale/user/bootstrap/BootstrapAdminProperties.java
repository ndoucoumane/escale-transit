package com.escale.user.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Compte administrateur créé au premier démarrage, uniquement si la base ne contient aucun utilisateur.
 * À fournir par variables d'environnement, puis à retirer une fois le compte créé.
 */
@ConfigurationProperties(prefix = "escale.bootstrap.admin")
public record BootstrapAdminProperties(
        String email,
        String password,
        @DefaultValue("Administrateur") String firstName,
        @DefaultValue("ESCALE") String lastName) {

    public boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }

    @Override
    public String toString() {
        return "BootstrapAdminProperties[email=%s, password=***]".formatted(email);
    }
}
