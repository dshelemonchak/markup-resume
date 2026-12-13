package io.github.dshelemonchak.markupresume.oauth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;

/**
 * Keeps authorization codes, access and refresh tokens only as SHA-256 hashes (ADR-0028), as the Node app did: a
 * leaked database holds no token that works. Tokens are looked up by the hash of what the client sends. An
 * authorization read back carries the hashes, which save keeps as they are. SAS's introspection and revocation
 * endpoints compare raw values with those and find nothing; no client of this server can call them.
 */
class HashedTokenAuthorizationService implements OAuth2AuthorizationService {

    /** Marks a stored hash. Tokens are base64url, which has no colon, so no token starts with it. */
    private static final String HASHED = "sha256:";

    private final OAuth2AuthorizationService authorizationService;

    HashedTokenAuthorizationService(OAuth2AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Override
    public void save(OAuth2Authorization authorization) {
        OAuth2Authorization.Builder hashed = OAuth2Authorization.from(authorization);
        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        if (code != null) {
            OAuth2AuthorizationCode token = code.getToken();
            hashed.token(
                    new OAuth2AuthorizationCode(
                            stored(token.getTokenValue()), token.getIssuedAt(), token.getExpiresAt()),
                    metadata -> {});
        }
        OAuth2Authorization.Token<OAuth2AccessToken> access = authorization.getAccessToken();
        if (access != null) {
            OAuth2AccessToken token = access.getToken();
            hashed.token(
                    new OAuth2AccessToken(
                            token.getTokenType(),
                            stored(token.getTokenValue()),
                            token.getIssuedAt(),
                            token.getExpiresAt(),
                            token.getScopes()),
                    metadata -> {});
        }
        OAuth2Authorization.Token<OAuth2RefreshToken> refresh = authorization.getRefreshToken();
        if (refresh != null) {
            OAuth2RefreshToken token = refresh.getToken();
            hashed.token(
                    new OAuth2RefreshToken(stored(token.getTokenValue()), token.getIssuedAt(), token.getExpiresAt()),
                    metadata -> {});
        }
        authorizationService.save(hashed.build());
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        authorizationService.remove(authorization);
    }

    @Override
    public OAuth2Authorization findById(String id) {
        return authorizationService.findById(id);
    }

    /** The state of a consent in progress is no token: it is kept and looked up as it is. */
    @Override
    public OAuth2Authorization findByToken(String token, OAuth2TokenType tokenType) {
        if (tokenType != null && OAuth2ParameterNames.STATE.equals(tokenType.getValue())) {
            return authorizationService.findByToken(token, tokenType);
        }
        return authorizationService.findByToken(hash(token), tokenType);
    }

    /** A value read back is already a hash; only a new token is hashed. */
    private static String stored(String value) {
        return value.startsWith(HASHED) ? value : hash(value);
    }

    /** Always hashes what a client sends, so a hash taken from the database is no token either. */
    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HASHED + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is missing from this JVM", impossible);
        }
    }
}
