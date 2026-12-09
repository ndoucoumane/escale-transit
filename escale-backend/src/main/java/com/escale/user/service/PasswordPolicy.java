package com.escale.user.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.escale.common.exception.ValidationException;
import com.escale.security.SecurityProperties;
import org.springframework.stereotype.Component;

/**
 * Politique de mot de passe, alignée sur les recommandations NIST SP 800-63B : on privilégie la longueur
 * plutôt que des règles de composition. BCrypt ignore au-delà de 72 octets : on refuse donc les mots de
 * passe plus longs plutôt que de les tronquer silencieusement.
 */
@Component
public class PasswordPolicy {

    static final int BCRYPT_MAX_BYTES = 72;
    /** En deçà, l'identifiant est trop court pour que sa présence dans le mot de passe soit significative. */
    private static final int MIN_IDENTIFIER_LENGTH_CHECKED = 4;

    private final int minLength;

    public PasswordPolicy(SecurityProperties properties) {
        this.minLength = properties.password().minLength();
    }

    public void validate(String password, String email, String field) {
        if (password == null || password.isBlank()) {
            throw ValidationException.ofField(field, "Le mot de passe est obligatoire.");
        }
        if (password.codePointCount(0, password.length()) < minLength) {
            throw ValidationException.ofField(field,
                    "Le mot de passe doit contenir au moins %d caractères.".formatted(minLength));
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw ValidationException.ofField(field, "Le mot de passe est trop long (72 octets maximum).");
        }
        if (password.chars().distinct().count() < 4) {
            throw ValidationException.ofField(field, "Le mot de passe est trop répétitif.");
        }
        String identifier = email == null ? "" : localPart(email);
        if (identifier.length() >= MIN_IDENTIFIER_LENGTH_CHECKED
                && password.toLowerCase(Locale.ROOT).contains(identifier)) {
            throw ValidationException.ofField(field, "Le mot de passe ne doit pas contenir l'identifiant de l'utilisateur.");
        }
    }

    private static String localPart(String email) {
        int at = email.indexOf('@');
        return (at > 0 ? email.substring(0, at) : email).toLowerCase(Locale.ROOT);
    }
}
