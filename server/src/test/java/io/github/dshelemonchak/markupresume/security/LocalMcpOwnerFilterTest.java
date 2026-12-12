package io.github.dshelemonchak.markupresume.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.UserService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class LocalMcpOwnerFilterTest {

    private static final CurrentUser OWNER = new CurrentUser(UUID.randomUUID(), "Alex");

    private final UserService userService = mock(UserService.class);
    private final MockFilterChain chain = new MockFilterChain();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void forgetTheCaller() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void letsAClientOnThisMachineThroughAsTheOwner() throws Exception {
        given(userService.findByGitHubId("1234")).willReturn(Optional.of(OWNER));

        new LocalMcpOwnerFilter(userService, "1234").doFilter(mcpRequest("localhost:3001"), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isEqualTo(OWNER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"markup.example", "localhost.evil.example:3001"})
    void refusesARequestForAnotherHost(String host) throws Exception {
        new LocalMcpOwnerFilter(userService, "1234").doFilter(mcpRequest(host), response, chain);

        assertRefused(403, "{\"error\":\"forbidden\"}");
    }

    @Test
    void refusesAWebPageFromAnotherOrigin() throws Exception {
        MockHttpServletRequest request = mcpRequest("localhost:3001");
        request.addHeader("Origin", "https://evil.example");

        new LocalMcpOwnerFilter(userService, "1234").doFilter(request, response, chain);

        assertRefused(403, "{\"error\":\"forbidden\"}");
    }

    @Test
    void saysHowToSetTheOwnerWhenNoneIsSet() throws Exception {
        new LocalMcpOwnerFilter(userService, "").doFilter(mcpRequest("localhost:3001"), response, chain);

        assertRefused(503, "OWNER_GITHUB_ID is not set.");
    }

    @Test
    void saysTheOwnerMustSignInOnceWhenTheyHaveNot() throws Exception {
        given(userService.findByGitHubId("1234")).willReturn(Optional.empty());

        new LocalMcpOwnerFilter(userService, "1234").doFilter(mcpRequest("localhost:3001"), response, chain);

        assertRefused(503, "Nobody has signed in with GitHub user 1234 yet.");
    }

    private static MockHttpServletRequest mcpRequest(String host) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.addHeader("Host", host);
        return request;
    }

    private void assertRefused(int status, String bodyPart) throws Exception {
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentAsString()).contains(bodyPart);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
