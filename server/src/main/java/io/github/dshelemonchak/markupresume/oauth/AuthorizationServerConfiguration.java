package io.github.dshelemonchak.markupresume.oauth;

import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2AccessTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;

/**
 * What Spring Authorization Server keeps and issues (ADR-0028): clients, authorizations and consents in Postgres,
 * opaque tokens only, stored as hashes. With no signing key there is nothing a deploy could rotate away, and MCP looks a token up in
 * the database, so revoking one takes effect at once.
 */
@Configuration
class AuthorizationServerConfiguration {

    private static final StringKeyGenerator REFRESH_TOKENS =
            new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 96);

    @Bean
    AuthorizationServerSettings authorizationServerSettings(@Value("${markup.app-origin}") String appOrigin) {
        return AuthorizationServerSettings.builder()
                .issuer(appOrigin)
                .authorizationEndpoint("/oauth/authorize")
                .tokenEndpoint("/oauth/token")
                .clientRegistrationEndpoint("/oauth/register")
                .build();
    }

    @Bean
    RegisteredClientRepository registeredClientRepository(JdbcOperations jdbc) {
        return new JdbcRegisteredClientRepository(jdbc);
    }

    @Bean
    OAuth2AuthorizationService authorizationService(
            JdbcOperations jdbc, RegisteredClientRepository registeredClientRepository) {
        return new HashedTokenAuthorizationService(
                new JdbcOAuth2AuthorizationService(jdbc, registeredClientRepository));
    }

    @Bean
    OAuth2AuthorizationConsentService authorizationConsentService(
            JdbcOperations jdbc, RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, registeredClientRepository);
    }

    /** Access tokens name the MCP endpoint as their audience: the only resource they are issued for (RFC 8707). */
    @Bean
    OAuth2TokenGenerator<OAuth2Token> tokenGenerator(@Value("${markup.mcp-url}") String mcpUrl) {
        OAuth2AccessTokenGenerator accessTokens = new OAuth2AccessTokenGenerator();
        accessTokens
                .setAccessTokenCustomizer( // SAS stores the claims as JSON that only takes the JDK's collection types
                        // it lists; List.of is not one.
                        context -> context.getClaims().audience(Collections.singletonList(mcpUrl)));
        OAuth2TokenGenerator<OAuth2RefreshToken> refreshTokens = AuthorizationServerConfiguration::refreshToken;
        return new DelegatingOAuth2TokenGenerator(accessTokens, refreshTokens);
    }

    /**
     * SAS's own generator gives public clients no refresh token, but every MCP client is public and OAuth 2.1 lets
     * them have one when it is rotated on use, as reuseRefreshTokens(false) does.
     */
    private static OAuth2RefreshToken refreshToken(OAuth2TokenContext context) {
        if (!OAuth2TokenType.REFRESH_TOKEN.equals(context.getTokenType())) {
            return null;
        }
        Instant issuedAt = Instant.now();
        return new OAuth2RefreshToken(
                REFRESH_TOKENS.generateKey(),
                issuedAt,
                issuedAt.plus(context.getRegisteredClient().getTokenSettings().getRefreshTokenTimeToLive()));
    }

    /**
     * The registration endpoint also takes an initial access token, a JWT, and needs a decoder for it. Registration
     * here is open and nothing signs JWTs, so no such token is valid.
     */
    @Bean
    JwtDecoder noInitialAccessTokens() {
        return token -> {
            throw new BadJwtException("Registration takes no access token");
        };
    }
}
