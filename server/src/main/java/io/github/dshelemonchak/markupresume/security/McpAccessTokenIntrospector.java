package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.UserService;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

/**
 * Who a hosted MCP call acts for (ADR-0028), as the Node app's verifyAccessToken: an access token this app's
 * authorization server issued for the MCP endpoint, looked up where it keeps them, so a revoked token stops at once.
 */
class McpAccessTokenIntrospector implements OpaqueTokenIntrospector {

    /** The attribute that carries the token's user to the authentication the MCP tools read. */
    static final String USER = "user";

    /** The attribute that carries the id of the token's authorization: which of the user's clients calls. */
    static final String AUTHORIZATION = "authorization";

    private final OAuth2AuthorizationService authorizationService;
    private final UserService userService;
    private final String mcpUrl;

    McpAccessTokenIntrospector(
            OAuth2AuthorizationService authorizationService, UserService userService, String mcpUrl) {
        this.authorizationService = authorizationService;
        this.userService = userService;
        this.mcpUrl = mcpUrl;
    }

    @Override
    public OAuth2AuthenticatedPrincipal introspect(String token) {
        OAuth2Authorization authorization = authorizationService.findByToken(token, OAuth2TokenType.ACCESS_TOKEN);
        if (authorization == null) {
            throw invalid();
        }
        OAuth2Authorization.Token<OAuth2AccessToken> accessToken = authorization.getAccessToken();
        // A token issued for another resource is refused, even a valid one of ours (RFC 8707).
        if (!accessToken.isActive()
                || !(accessToken.getClaims().get("aud") instanceof Collection<?> audience
                        && audience.contains(mcpUrl))) {
            throw invalid();
        }
        CurrentUser user = userService
                .findById(UUID.fromString(authorization.getPrincipalName()))
                .orElseThrow(McpAccessTokenIntrospector::invalid);
        return new DefaultOAuth2AuthenticatedPrincipal(
                user.id().toString(), Map.of(USER, user, AUTHORIZATION, authorization.getId()), List.of());
    }

    private static BadOpaqueTokenException invalid() {
        return new BadOpaqueTokenException("The access token is invalid or has expired.");
    }
}
