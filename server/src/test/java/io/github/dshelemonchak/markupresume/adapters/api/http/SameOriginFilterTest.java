package io.github.dshelemonchak.markupresume.adapters.api.http;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SameOriginFilterTest {

    private static final String APP_ORIGIN = "https://cv.example";

    private final SameOriginFilter filter = new SameOriginFilter(APP_ORIGIN);
    private final MockFilterChain chain = new MockFilterChain();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD"})
    void letsReadsThroughWithoutAnOrigin(String method) throws Exception {
        filter.doFilter(new MockHttpServletRequest(method, "/api/v1/resumes"), response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void letsAWriteFromTheAppThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/resumes");
        request.addHeader("Origin", APP_ORIGIN);

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example", "https://cv.example.evil", ""})
    void refusesAWriteFromAnywhereElse(String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/resumes");
        request.addHeader("Origin", origin);

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"forbidden-origin\"}");
    }

    @Test
    void refusesAWriteWithNoOriginAtAll() throws Exception {
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/resumes"), response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/logout", "/api/health"})
    void leavesWhatIsNotTheApiAlone(String path) throws Exception {
        filter.doFilter(new MockHttpServletRequest("POST", path), response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
