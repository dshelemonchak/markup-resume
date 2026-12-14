package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.oauth.AuthorizationServer;
import io.github.dshelemonchak.markupresume.oauth.RateLimitFilter;
import io.github.dshelemonchak.markupresume.session.SessionAuthentication;
import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionService;
import io.github.dshelemonchak.markupresume.signin.GitHubSignIn;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** Who gets into the API, as the Node app's http-app.ts decides it: the session cookie, and nothing else. */
@Configuration
class ApiSecurity {

    /**
     * Health and the style library, which are the same for everyone. They are their own chain so that no session is
     * looked up for them: a browser sends the session cookie with every font, and these answers must not need the
     * database.
     */
    @Bean
    @Order(1)
    SecurityFilterChain openFilterChain(HttpSecurity http) throws Exception {
        return http.securityMatcher("/api/health", "/api/v1/fonts/**", "/api/v1/icons/**")
                .authorizeHttpRequests(routes -> routes.anyRequest().permitAll())
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .build();
    }

    /**
     * The authorization server for MCP connectors. The user is the session's, as in the API; registration and the
     * token endpoint are limited per address, as in the Node app.
     */
    @Bean
    @Order(2)
    SecurityFilterChain authorizationServerFilterChain(
            HttpSecurity http,
            SessionService sessionService,
            AuthorizationServer authorizationServer,
            @Value("${markup.app-origin}") String appOrigin)
            throws Exception {
        return http.securityMatcher("/oauth/**", "/.well-known/oauth-authorization-server")
                .oauth2AuthorizationServer(authorizationServer::configure)
                .authorizeHttpRequests(
                        routes -> routes.requestMatchers("/.well-known/oauth-authorization-server", "/oauth/register")
                                .permitAll()
                                .anyRequest()
                                .authenticated())
                .addFilterBefore(
                        new RateLimitFilter("/oauth/register", 10, Duration.ofHours(1)),
                        SecurityContextHolderFilter.class)
                .addFilterBefore(
                        new RateLimitFilter("/oauth/token", 60, Duration.ofMinutes(1)),
                        SecurityContextHolderFilter.class)
                .addFilterBefore(new SameOriginFilter(appOrigin), AuthorizationFilter.class)
                // Early: SAS reads the user when it first checks an authorization request, before AuthorizationFilter.
                .addFilterAfter(new SessionAuthenticationFilter(sessionService), SecurityContextHolderFilter.class)
                .addFilterAfter(
                        new RateLimitFilter(
                                "GET",
                                "/oauth/authorize",
                                30,
                                Duration.ofHours(1),
                                request -> SecurityContextHolder.getContext().getAuthentication()
                                                instanceof SessionAuthentication user
                                        ? user.getName()
                                        : null),
                        SessionAuthenticationFilter.class)
                .exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
                        new SignInFirstEntryPoint(),
                        PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/oauth/**")))
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // SAS skips CSRF tokens on its endpoints; SameOriginFilter guards the consent form's POST.
                .csrf(csrf -> csrf.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .build();
    }

    @Bean
    SecurityFilterChain apiFilterChain(
            HttpSecurity http,
            SessionService sessionService,
            GitHubSignIn gitHubSignIn,
            @Value("${markup.app-origin}") String appOrigin)
            throws Exception {
        return http.authorizeHttpRequests(routes -> routes.requestMatchers("/api/v1/**")
                        .authenticated()
                        // What is left is still the Node app's; Caddy decides what reaches this server.
                        .anyRequest()
                        .permitAll())
                .addFilterBefore(new SameOriginFilter(appOrigin), AuthorizationFilter.class)
                .addFilterBefore(new SessionAuthenticationFilter(sessionService), AuthorizationFilter.class)
                .oauth2Login(gitHubSignIn)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(new UnauthenticatedEntryPoint())
                        .accessDeniedHandler(new ForbiddenAccessHandler()))
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // SameOriginFilter guards writes instead: the UI sends Node no CSRF token, so a token would 403 it.
                .csrf(csrf -> csrf.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                // A CV document is shown in an iframe of the app's own page; its own CSP keeps it sandboxed.
                .headers(headers -> headers.frameOptions(frames -> frames.disable()))
                .build();
    }
}
