package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.claude.ClaudeActivityFilter;
import io.github.dshelemonchak.markupresume.claude.ClaudeSessions;
import io.github.dshelemonchak.markupresume.user.UserService;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.resource.OAuth2ProtectedResourceMetadata;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/**
 * Who calls /mcp (ADR-0028), decided by MCP_URL as in the Node app's mcpAuthKind: plain http on this machine is a
 * local run, for the owner (see {@link LocalMcpOwnerFilter}); https is hosted, for the user of an OAuth token.
 */
@Configuration
public class McpSecurity {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 1)
    SecurityFilterChain mcpChain(
            HttpSecurity http,
            UserService userService,
            ClaudeSessions claudeSessions,
            OAuth2AuthorizationService authorizationService,
            @Value("${markup.mcp-url}") String mcpUrl,
            @Value("${markup.app-origin}") String appOrigin,
            @Value("${markup.owner-github-id}") String ownerGitHubId)
            throws Exception {
        http.sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        if (isLocal(mcpUrl)) {
            http.securityMatcher("/mcp/**")
                    .authorizeHttpRequests(routes -> routes.anyRequest().authenticated())
                    .addFilterBefore(new LocalMcpOwnerFilter(userService, ownerGitHubId), AuthorizationFilter.class)
                    .addFilterAfter(new ClaudeActivityFilter(claudeSessions), AuthorizationFilter.class);
        } else {
            // Without a valid token: 401 with the challenge that leads the client to sign-in.
            BearerTokenAuthenticationEntryPoint signInFirst = new BearerTokenAuthenticationEntryPoint();
            String metadataUrl = resourceMetadataUrl(mcpUrl);
            signInFirst.setResourceMetadataParameterResolver(request -> metadataUrl);
            http.securityMatcher("/mcp/**", "/.well-known/oauth-protected-resource/**")
                    .authorizeHttpRequests(routes -> routes.anyRequest().authenticated())
                    .addFilterAfter(new ClaudeActivityFilter(claudeSessions), AuthorizationFilter.class)
                    .oauth2ResourceServer(resource -> resource.authenticationEntryPoint(signInFirst)
                            .protectedResourceMetadata(metadata -> metadata.protectedResourceMetadataCustomizer(
                                    described -> describe(described, mcpUrl, appOrigin)))
                            .opaqueToken(tokens -> tokens.introspector(
                                            new McpAccessTokenIntrospector(authorizationService, userService, mcpUrl))
                                    .authenticationConverter(McpSecurity::asCaller)));
        }
        return http.build();
    }

    /** The token's user, as the tools read the caller, and its authorization, as the Claude status tells clients. */
    private static Authentication asCaller(String token, OAuth2AuthenticatedPrincipal principal) {
        UsernamePasswordAuthenticationToken caller = UsernamePasswordAuthenticationToken.authenticated(
                principal.getAttribute(McpAccessTokenIntrospector.USER), null, List.of());
        caller.setDetails(principal.getAttribute(McpAccessTokenIntrospector.AUTHORIZATION));
        return caller;
    }

    /**
     * The resource's metadata as the Node app served it (RFC 9728), at any path under the well-known one: Spring's
     * defaults take the resource from the request, which behind Caddy is not the site, and add claims Node had not.
     */
    private static void describe(OAuth2ProtectedResourceMetadata.Builder metadata, String mcpUrl, String appOrigin) {
        metadata.resource(mcpUrl).authorizationServer(appOrigin).resourceName("Markup Résumé");
        metadata.claims(
                claims -> claims.keySet().retainAll(Set.of("resource", "authorization_servers", "resource_name")));
    }

    /**
     * Where the resource's metadata is (RFC 9728): the well-known path before the resource's own path, as the Node
     * app's getOAuthProtectedResourceMetadataUrl builds it.
     */
    private static String resourceMetadataUrl(String mcpUrl) {
        URI url = URI.create(mcpUrl);
        return url.getScheme() + "://" + url.getRawAuthority() + "/.well-known/oauth-protected-resource"
                + url.getRawPath();
    }

    /** Local for plain http on this machine, hosted for https; plain http anywhere else would send tokens in clear. */
    static boolean isLocal(String mcpUrl) {
        URI url = URI.create(mcpUrl);
        if ("https".equals(url.getScheme())) {
            return false;
        }
        if ("http".equals(url.getScheme()) && LocalMcpOwnerFilter.isLoopback(mcpUrl)) {
            return true;
        }
        throw new IllegalStateException("MCP_URL must be https, or http on localhost for a local run: " + mcpUrl);
    }
}
