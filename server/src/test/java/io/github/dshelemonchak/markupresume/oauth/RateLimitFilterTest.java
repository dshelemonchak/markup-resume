package io.github.dshelemonchak.markupresume.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private final RateLimitFilter authorizePerUser = new RateLimitFilter(
            "GET", "/oauth/authorize", 2, Duration.ofHours(1), request -> request.getHeader("X-User"));

    @Test
    void stopsAUsersGetsToTheLimitAndCountsUsersApart() throws Exception {
        assertThat(get("alex")).isEqualTo(200);
        assertThat(get("alex")).isEqualTo(200);
        assertThat(get("alex")).isEqualTo(429);
        assertThat(get("blair")).isEqualTo(200);
    }

    @Test
    void countsAPathWrittenWithPercentEncoding() throws Exception {
        assertThat(get("alex")).isEqualTo(200);
        assertThat(get("alex")).isEqualTo(200);

        assertThat(get("alex", "/oauth/%61uthorize")).isEqualTo(429);
    }

    @Test
    void doesNotCountARequestWithoutACaller() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(get(null)).isEqualTo(200);
        }
    }

    @Test
    void ignoresOtherMethods() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest post = new MockHttpServletRequest("POST", "/oauth/authorize");
            post.addHeader("X-User", "alex");
            MockHttpServletResponse response = new MockHttpServletResponse();
            authorizePerUser.doFilter(post, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    private int get(String user) throws Exception {
        return get(user, "/oauth/authorize");
    }

    private int get(String user, String uri) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        if (user != null) {
            request.addHeader("X-User", user);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        authorizePerUser.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
