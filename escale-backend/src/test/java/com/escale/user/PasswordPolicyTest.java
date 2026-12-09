package com.escale.user;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import com.escale.common.exception.ValidationException;
import com.escale.security.SecurityProperties;
import com.escale.user.service.PasswordPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy(new SecurityProperties(
            new SecurityProperties.Jwt("x".repeat(40), "escale", Duration.ofMinutes(15)),
            new SecurityProperties.RefreshToken(Duration.ofDays(7), Duration.ofSeconds(10), "c", "/", true),
            new SecurityProperties.Login(5, Duration.ofMinutes(15)),
            new SecurityProperties.Password(12, 4)));

    @Test
    void acceptsLongPassphrase() {
        assertThatCode(() -> policy.validate("transit maritime à dakar", "awa@escale.sn", "password"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Court-1", "aaaaaaaaaaaaaaaa", "Moussa.Diop-2026!"})
    void rejectsShortRepetitiveOrIdentifierBasedPasswords(String password) {
        assertThatThrownBy(() -> policy.validate(password, "moussa.diop@escale.sn", "password"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsPasswordsBeyondBcryptLimitInsteadOfTruncating() {
        assertThatThrownBy(() -> policy.validate("é".repeat(40), "a@b.sn", "password"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("72 octets");
    }

    @Test
    void shortEmailLocalPartIsNotTreatedAsForbiddenSubstring() {
        assertThatCode(() -> policy.validate("transit maritime à dakar", "a@escale.sn", "password"))
                .doesNotThrowAnyException();
    }
}
