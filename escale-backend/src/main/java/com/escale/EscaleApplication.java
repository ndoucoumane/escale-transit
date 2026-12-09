package com.escale;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

// Pas d'utilisateur en mémoire généré : l'authentification repose exclusivement sur le module auth.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class EscaleApplication {

    public static void main(String[] args) {
        SpringApplication.run(EscaleApplication.class, args);
    }
}
