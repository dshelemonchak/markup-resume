package io.github.dshelemonchak.markupresume.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClientRegistrationsTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://claude.ai/api/mcp/auth_callback",
                "http://localhost:6274/callback",
                "http://127.0.0.1/cb",
                "http://[::1]:8080/cb"
            })
    void allowsHttpsAndLoopbackHttp(String redirectUri) {
        assertThat(ClientRegistrations.isAllowedRedirectUri(redirectUri)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://example.com/cb",
                "https://example.com/cb#fragment",
                "https://example.com/cb#",
                "javascript:alert(1)",
                "custom-app:/callback",
                "https:///no-host",
                "not a uri"
            })
    void refusesEverythingElse(String redirectUri) {
        assertThat(ClientRegistrations.isAllowedRedirectUri(redirectUri)).isFalse();
    }
}
