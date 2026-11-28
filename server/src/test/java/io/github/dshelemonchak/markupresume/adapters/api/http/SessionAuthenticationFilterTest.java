package io.github.dshelemonchak.markupresume.adapters.api.http;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.app.signin.ResolveSession;
import io.github.dshelemonchak.markupresume.app.signin.SessionTokens;
import io.github.dshelemonchak.markupresume.app.testing.InMemorySessionRepository;
import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.user.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class SessionAuthenticationFilterTest {

    private static final String TOKEN = "A".repeat(43);
    private static final Session ALEX =
            new Session(UUID.randomUUID(), new User(UUID.randomUUID(), "Alex"), Instant.now());

    private SessionAuthenticationFilter filter;
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void setUp() {
        InMemorySessionRepository sessions = new InMemorySessionRepository();
        sessions.add(
                SessionTokens.hash(TOKEN).orElseThrow(), ALEX, ALEX.lastSeenAt().plus(Duration.ofDays(30)));
        filter = new SessionAuthenticationFilter(new ResolveSession(sessions, Clock.systemUTC()));
    }

    @AfterEach
    void clearTheContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesTheSessionOfTheCookie() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/user");
        request.setCookies(new Cookie(SessionAuthenticationFilter.SESSION_COOKIE, TOKEN));

        Authentication authenticated = authenticationDuring(request);

        assertThat(authenticated).isInstanceOf(SessionAuthentication.class);
        assertThat(((SessionAuthentication) authenticated).session()).isEqualTo(ALEX);
        assertThat(authenticated.getPrincipal()).isEqualTo(ALEX.user());
    }

    @Test
    void leavesARequestWithoutASessionCookieAnonymous() throws Exception {
        assertThat(authenticationDuring(new MockHttpServletRequest("GET", "/api/v1/user")))
                .isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void leavesARequestWithACookieThatIsNotASessionAnonymous() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/user");
        request.setCookies(
                new Cookie("other", TOKEN), new Cookie(SessionAuthenticationFilter.SESSION_COOKIE, "B".repeat(43)));

        assertThat(authenticationDuring(request)).isNull();
    }

    private Authentication authenticationDuring(MockHttpServletRequest request) throws Exception {
        Authentication[] seen = new Authentication[1];
        FilterChain chain = (seenRequest, seenResponse) ->
                seen[0] = SecurityContextHolder.getContext().getAuthentication();

        filter.doFilter(request, response, chain);

        return seen[0];
    }
}
