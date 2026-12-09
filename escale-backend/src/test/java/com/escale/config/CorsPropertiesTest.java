package com.escale.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;

import org.junit.jupiter.api.Test;

class CorsPropertiesTest {

    @Test
    void rejectsWildcardOriginWithCredentials() {
        assertThatIllegalStateException().isThrownBy(() ->
                new CorsProperties(List.of("*"), List.of("GET"), List.of(), List.of(), true, 3600));
    }

    @Test
    void trimsAndDropsBlankValues() {
        var properties = new CorsProperties(List.of(" http://localhost:5173 ", ""), null, null, null, true, 60);

        assertThat(properties.allowedOrigins()).containsExactly("http://localhost:5173");
        assertThat(properties.allowedMethods()).isEmpty();
    }
}
