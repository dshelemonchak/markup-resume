package io.github.dshelemonchak.markupresume.oauth;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.OAuth2TokenFormat;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.util.StringUtils;

/**
 * Dynamic client registration (RFC 7591) with the Node app's rules: public clients of the code flow with refresh
 * tokens, and redirect URIs that are https or loopback http. Whatever else a client asks for, it gets the one scope.
 */
final class ClientRegistrations {

    static final String SCOPE = "mcp";

    /** The hosts a plain-http redirect URI may name: only this machine, where a native app listens for the code. */
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    /** RFC 7591's error code, which OAuth2ErrorCodes does not have. */
    private static final String INVALID_CLIENT_METADATA = "invalid_client_metadata";

    private static final Set<String> GRANT_TYPES = Set.of("authorization_code", "refresh_token");

    private ClientRegistrations() {}

    static void check(OAuth2ClientRegistrationAuthenticationContext context) {
        OAuth2ClientRegistrationAuthenticationToken request = context.getAuthentication();
        OAuth2ClientRegistration registration = request.getClientRegistration();
        List<String> redirectUris = registration.getRedirectUris();
        if (redirectUris == null || redirectUris.isEmpty() || redirectUris.size() > 10) {
            throw refusal(OAuth2ErrorCodes.INVALID_REDIRECT_URI, "redirect_uris must list one to ten URIs.");
        }
        for (String redirectUri : redirectUris) {
            if (!isAllowedRedirectUri(redirectUri)) {
                throw refusal(
                        OAuth2ErrorCodes.INVALID_REDIRECT_URI,
                        "Not an allowed redirect URI (https, or http on localhost): " + redirectUri);
            }
        }
        String authMethod = registration.getTokenEndpointAuthenticationMethod();
        if (authMethod != null && !authMethod.equals(ClientAuthenticationMethod.NONE.getValue())) {
            throw refusal(
                    INVALID_CLIENT_METADATA, "Only public clients are supported: token_endpoint_auth_method none.");
        }
        if (registration.getGrantTypes() != null && !GRANT_TYPES.containsAll(registration.getGrantTypes())) {
            throw refusal(INVALID_CLIENT_METADATA, "grant_types may only be authorization_code and refresh_token.");
        }
        if (registration.getResponseTypes() != null && !Set.of("code").containsAll(registration.getResponseTypes())) {
            throw refusal(INVALID_CLIENT_METADATA, "response_types may only be code.");
        }
        if (registration.getClientName() != null && registration.getClientName().length() > 200) {
            throw refusal(INVALID_CLIENT_METADATA, "client_name must be a string of at most 200 characters.");
        }
    }

    /** The client as SAS keeps it, built here rather than from the request: none of its settings are the client's. */
    static RegisteredClient toRegisteredClient(OAuth2ClientRegistration registration) {
        RegisteredClient.Builder client = RegisteredClient.withId(
                        UUID.randomUUID().toString())
                .clientId(UUID.randomUUID().toString())
                .clientIdIssuedAt(Instant.now())
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(uris -> uris.addAll(registration.getRedirectUris()))
                .scope(SCOPE)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(true)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .authorizationCodeTimeToLive(Duration.ofMinutes(1))
                        .accessTokenTimeToLive(Duration.ofHours(1))
                        .accessTokenFormat(OAuth2TokenFormat.REFERENCE)
                        .refreshTokenTimeToLive(Duration.ofDays(30))
                        .reuseRefreshTokens(false)
                        .build());
        if (StringUtils.hasText(registration.getClientName())) {
            client.clientName(registration.getClientName().trim());
        }
        return client.build();
    }

    /**
     * https, or http to a loopback host, with no fragment (OAuth 2.1). Anything else could hand the code to a page an
     * attacker controls.
     */
    static boolean isAllowedRedirectUri(String value) {
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException notAUri) {
            return false;
        }
        if (value.contains("#") || uri.getHost() == null) {
            return false;
        }
        return "https".equals(uri.getScheme())
                || ("http".equals(uri.getScheme()) && LOOPBACK_HOSTS.contains(uri.getHost()));
    }

    private static OAuth2AuthenticationException refusal(String error, String description) {
        return new OAuth2AuthenticationException(new OAuth2Error(error, description, null));
    }
}
