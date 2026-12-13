package io.github.dshelemonchak.markupresume.oauth;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Component;

/**
 * The MCP clients a user has connected through OAuth: an authorization whose refresh token still works, so the
 * client can call MCP without the user signing in again.
 */
@Component
public class OAuthConnections {

    /** One connection: the authorization's id, the name the client registered with, when the user allowed it. */
    public record OAuthConnection(String id, String clientName, Instant connectedAt) {}

    private final JdbcOperations jdbc;
    private final OAuth2AuthorizationService authorizationService;
    private final RegisteredClientRepository registeredClientRepository;

    OAuthConnections(
            JdbcOperations jdbc,
            OAuth2AuthorizationService authorizationService,
            RegisteredClientRepository registeredClientRepository) {
        this.jdbc = jdbc;
        this.authorizationService = authorizationService;
        this.registeredClientRepository = registeredClientRepository;
    }

    /** SAS can look authorizations up by id or token only, so the user's ids come from its table. */
    public List<OAuthConnection> live(UUID userId) {
        return jdbc
                .queryForList(
                        "select id from oauth2_authorization where principal_name = ? and refresh_token_expires_at > now()",
                        String.class,
                        userId.toString())
                .stream()
                .map(authorizationService::findById)
                .filter(authorization -> authorization != null
                        && authorization.getRefreshToken() != null
                        && authorization.getRefreshToken().isActive())
                .map(this::toConnection)
                .toList();
    }

    private OAuthConnection toConnection(OAuth2Authorization authorization) {
        RegisteredClient client = registeredClientRepository.findById(authorization.getRegisteredClientId());
        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        // The code stays with the authorization while its refresh token rotates: it says when the user allowed it.
        Instant connectedAt = Objects.requireNonNullElse(code, authorization.getRefreshToken())
                .getToken()
                .getIssuedAt();
        return new OAuthConnection(authorization.getId(), client == null ? null : client.getClientName(), connectedAt);
    }
}
