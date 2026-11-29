package io.github.dshelemonchak.markupresume.adapters.api.http;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

class ForbiddenAccessHandlerTest {

    @Test
    void turnsADeniedRequestAwayInTheApiShape() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ForbiddenAccessHandler()
                .handle(
                        new MockHttpServletRequest("GET", "/api/v1/resumes"),
                        response,
                        new AccessDeniedException("a rule turned it away"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"forbidden\"}");
        assertThat(response.getContentType()).isEqualTo("application/json;charset=UTF-8");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    }
}
