package com.interviewbank.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

class RequestLogTest {

    @ParameterizedTest
    @CsvSource({
            "/practice/0b7c7f4e-2d39-4c1e-9a55-1c9f7a1e2b3d/q/3, /practice/{id}/q/{n}",
            "/api/question-sets/42/export, /api/question-sets/{n}/export",
            "/questions, /questions",
            "/sets/12a, /sets/12a",
    })
    void routeWithoutAPatternHidesIdentifiers(String path, String route) {
        assertThat(RequestLog.route(new MockHttpServletRequest("GET", path))).isEqualTo(route);
    }

    @ParameterizedTest
    @CsvSource({"/practice/{sessionId}/q/{n}", "/api/practice/sessions/{id}/answers"})
    void routeIsTheMatchedPattern(String pattern) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/whatever/123");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);

        assertThat(RequestLog.route(request)).isEqualTo(pattern);
    }
}
