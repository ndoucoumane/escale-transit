package com.escale.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestCorrelationFilterTest {

    private final RequestCorrelationFilter filter = new RequestCorrelationFilter();

    @Test
    void keepsSafeClientProvidedId() {
        assertThat(RequestCorrelationFilter.resolveRequestId("abc-123_XYZ.789")).isEqualTo("abc-123_XYZ.789");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "id\nINJECTED LOG LINE", "<script>alert(1)</script>"})
    void replacesMissingOrUnsafeIdWithUuid(String candidate) {
        String resolved = RequestCorrelationFilter.resolveRequestId(candidate);

        assertThat(UUID.fromString(resolved)).isNotNull();
    }

    @Test
    void exposesIdInResponseAndClearsMdcAfterRequest() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        String[] idSeenDuringRequest = new String[1];

        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                idSeenDuringRequest[0] = MDC.get(RequestCorrelationFilter.MDC_KEY);
            }
        });

        assertThat(response.getHeader(RequestCorrelationFilter.HEADER)).isEqualTo(idSeenDuringRequest[0]).isNotBlank();
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }
}
