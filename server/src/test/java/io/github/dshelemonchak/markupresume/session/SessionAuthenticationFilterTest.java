package io.github.dshelemonchak.markupresume.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class SessionAuthenticationFilterTest {

    private static final String TOKEN = "A".repeat(43);
    private static final CurrentUser ALEX = new CurrentUser(UUID.randomUUID(), "Alex");

    @Mock
    private SessionService sessionService;

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clearTheContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesTheSessionOfTheCookie() throws Exception {
        given(sessionService.resolve(TOKEN)).willReturn(Optional.of(ALEX));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/user");
        request.setCookies(new Cookie(SessionAuthenticationFilter.SESSION_COOKIE, TOKEN));

        Authentication authenticated = authenticationDuring(request);

        assertThat(authenticated).isInstanceOf(SessionAuthentication.class);
        assertThat(authenticated.getPrincipal()).isEqualTo(ALEX);
    }

    @Test
    void leavesARequestWithoutASessionCookieAnonymous() throws Exception {
        given(sessionService.resolve(any())).willReturn(Optional.empty());

        assertThat(authenticationDuring(new MockHttpServletRequest("GET", "/api/v1/user")))
                .isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void leavesARequestWithACookieThatIsNotASessionAnonymous() throws Exception {
        given(sessionService.resolve(any())).willReturn(Optional.empty());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/user");
        request.setCookies(
                new Cookie("other", TOKEN), new Cookie(SessionAuthenticationFilter.SESSION_COOKIE, "B".repeat(43)));

        assertThat(authenticationDuring(request)).isNull();
    }

    private Authentication authenticationDuring(MockHttpServletRequest request) throws Exception {
        Authentication[] seen = new Authentication[1];
        FilterChain chain = (seenRequest, seenResponse) ->
                seen[0] = SecurityContextHolder.getContext().getAuthentication();

        new SessionAuthenticationFilter(sessionService).doFilter(request, response, chain);

        return seen[0];
    }
}
