package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.user.UserService;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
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
            @Value("${markup.mcp-url}") String mcpUrl,
            @Value("${markup.owner-github-id}") String ownerGitHubId)
            throws Exception {
        http.securityMatcher("/mcp/**")
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        if (isLocal(mcpUrl)) {
            http.authorizeHttpRequests(routes -> routes.anyRequest().authenticated())
                    .addFilterBefore(new LocalMcpOwnerFilter(userService, ownerGitHubId), AuthorizationFilter.class);
        } else {
            // shortcut: hosted /mcp stays with the Node app until the Java one checks OAuth tokens.
            http.authorizeHttpRequests(routes -> routes.anyRequest().denyAll());
        }
        return http.build();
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
