package com.escale.transit.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.escale.common.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ContainerNumbersTest {

    /** CSQU3054383 est l'exemple de la norme ISO 6346 ; chiffres de contrôle recalculés indépendamment. */
    @ParameterizedTest
    @ValueSource(strings = {"CSQU3054383", "MSKU9070323", "TGHU9998880"})
    void acceptsNumbersWithCorrectCheckDigit(String number) {
        assertThat(ContainerNumbers.normalize(number, true, "containerNumber")).isEqualTo(number);
    }

    @Test
    void normalizesCaseAndSeparators() {
        assertThat(ContainerNumbers.normalize(" csqu 305438-3 ", true, "containerNumber")).isEqualTo("CSQU3054383");
    }

    @Test
    void rejectsWrongCheckDigitUnlessVerificationDisabled() {
        assertThatThrownBy(() -> ContainerNumbers.normalize("CSQU3054384", true, "containerNumber"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Chiffre de contrôle");
        assertThat(ContainerNumbers.normalize("CSQU3054384", false, "containerNumber")).isEqualTo("CSQU3054384");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CSQ3054383", "CSQX3054383", "1SQU3054383", "CSQU305438", "CSQU30543831"})
    void rejectsMalformedNumbers(String number) {
        assertThatThrownBy(() -> ContainerNumbers.normalize(number, false, "containerNumber"))
                .isInstanceOf(ValidationException.class);
    }
}
