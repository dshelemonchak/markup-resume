package io.github.dshelemonchak.markupresume.oauth;

import io.github.dshelemonchak.markupresume.session.SessionAuthentication;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationServerMetadata;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.authentication.AuthenticationConverter;
import org.springframework.stereotype.Component;

/**
 * The OAuth 2.1 authorization server for MCP connectors (ADR-0028), on Spring Authorization Server, as the Node app's
 * oauth-app.ts serves it:
 *
 * <pre>
 *   GET  /.well-known/oauth-authorization-server  metadata (RFC 8414)
 *   POST /oauth/register                          open dynamic client registration (RFC 7591)
 *   GET  /oauth/authorize                         checks the request; sign-in, then the consent page
 *   POST /oauth/authorize                         the answer on the consent page
 *   POST /oauth/token                             codes and refresh tokens for tokens
 * </pre>
 *
 * Tokens are only issued for the MCP endpoint (RFC 8707): any other {@code resource} is {@code invalid_target}.
 */
@Component
public class AuthorizationServer {

    private final String issuer;
    private final String mcpUrl;
    private final RegisteredClientRepository registeredClientRepository;

    AuthorizationServer(
            @Value("${markup.app-origin}") String issuer,
            @Value("${markup.mcp-url}") String mcpUrl,
            RegisteredClientRepository registeredClientRepository) {
        this.issuer = issuer;
        this.mcpUrl = mcpUrl;
        this.registeredClientRepository = registeredClientRepository;
    }

    /**
     * Applied to the authorization server's chain only. Not a Customizer bean: Spring Security applies those to every
     * HttpSecurity, which would put SAS, and its CSRF tokens, in front of the API.
     */
    public void configure(OAuth2AuthorizationServerConfigurer server) {
        AuthorizationResponses responses = new AuthorizationResponses(issuer);
        server.authorizationServerMetadataEndpoint(
                        metadata -> metadata.authorizationServerMetadataCustomizer(AuthorizationServer::describe))
                .clientRegistrationEndpoint(registration -> registration
                        .openRegistrationAllowed(true)
                        .authenticationProviders(providers -> providers.forEach(provider -> {
                            if (provider instanceof OAuth2ClientRegistrationAuthenticationProvider registrations) {
                                registrations.setAuthenticationValidator(ClientRegistrations::check);
                                registrations.setRegisteredClientConverter(ClientRegistrations::toRegisteredClient);
                            }
                        })))
                .authorizationEndpoint(authorization -> authorization
                        // Absolute: SAS would build it from the request's own host, which behind Caddy is not the site.
                        .consentPage(issuer + "/oauth/consent")
                        .authorizationRequestConverters(
                                converters -> converters.replaceAll(AuthorizationServer::withScopeAndStoredPrincipal))
                        .authenticationProviders(providers -> providers.forEach(provider -> {
                            if (provider instanceof OAuth2AuthorizationCodeRequestAuthenticationProvider requests) {
                                requests.setAuthenticationValidator(
                                        new OAuth2AuthorizationCodeRequestAuthenticationValidator()
                                                .andThen(this::requireMcpResource));
                            }
                        }))
                        .authorizationResponseHandler(responses::sendCode)
                        .errorResponseHandler(responses::sendError))
                .tokenEndpoint(token -> token.accessTokenRequestConverters(
                        converters -> converters.addFirst(this::refuseOtherResources)))
                .clientAuthentication(clientAuthentication -> clientAuthentication
                        .authenticationConverter(PublicClientRefresh::convert)
                        .authenticationProvider(new PublicClientRefresh(registeredClientRepository)));
    }

    /** The Node app's metadata, without the endpoints and methods of SAS that this server does not offer. */
    private static void describe(OAuth2AuthorizationServerMetadata.Builder metadata) {
        metadata.claims(claims -> {
            claims.keySet()
                    .retainAll(Set.of(
                            "issuer",
                            "authorization_endpoint",
                            "token_endpoint",
                            "registration_endpoint",
                            "response_types_supported",
                            "code_challenge_methods_supported"));
            claims.put("grant_types_supported", List.of("authorization_code", "refresh_token"));
            claims.put("token_endpoint_auth_methods_supported", List.of("none"));
            claims.put("authorization_response_iss_parameter_supported", true);
        });
    }

    /**
     * A request without a scope gets the one scope every client has: SAS treats a consent with no scope as denied.
     * The principal SAS keeps with the authorization is stored as JSON, which only takes Spring's own types, so it
     * is the user's id in one of them: whom the tokens act for.
     */
    private static AuthenticationConverter withScopeAndStoredPrincipal(AuthenticationConverter converter) {
        return request -> {
            Authentication converted = converter.convert(request);
            if (!(converted instanceof OAuth2AuthorizationCodeRequestAuthenticationToken codeRequest)) {
                return converted;
            }
            Authentication principal = (Authentication) codeRequest.getPrincipal();
            if (principal instanceof SessionAuthentication session) {
                principal = UsernamePasswordAuthenticationToken.authenticated(session.getName(), null, List.of());
            }
            return new OAuth2AuthorizationCodeRequestAuthenticationToken(
                    codeRequest.getAuthorizationUri(),
                    codeRequest.getClientId(),
                    principal,
                    codeRequest.getRedirectUri(),
                    codeRequest.getState(),
                    codeRequest.getScopes().isEmpty() ? Set.of(ClientRegistrations.SCOPE) : codeRequest.getScopes(),
                    codeRequest.getAdditionalParameters());
        };
    }

    private void requireMcpResource(OAuth2AuthorizationCodeRequestAuthenticationContext context) {
        OAuth2AuthorizationCodeRequestAuthenticationToken request = context.getAuthentication();
        Object resource = request.getAdditionalParameters().get("resource");
        if (resource != null && !(resource instanceof String value && isMcpResource(value))) {
            throw new OAuth2AuthorizationCodeRequestAuthenticationException(invalidTarget(), request);
        }
    }

    /** Checks the request and leaves converting it to the converters after this one. */
    private Authentication refuseOtherResources(HttpServletRequest request) {
        String[] resources = request.getParameterValues("resource");
        if (resources != null && !(resources.length == 1 && isMcpResource(resources[0]))) {
            throw new OAuth2AuthenticationException(invalidTarget());
        }
        return null;
    }

    /** Resource identifiers compare as URLs without a fragment or a trailing slash, as in Node. */
    private boolean isMcpResource(String resource) {
        return withoutFragmentAndSlash(resource).equals(withoutFragmentAndSlash(mcpUrl));
    }

    private static String withoutFragmentAndSlash(String uri) {
        return uri.replaceFirst("#.*$", "").replaceFirst("/$", "");
    }

    private OAuth2Error invalidTarget() {
        return new OAuth2Error("invalid_target", "Tokens are only issued for " + mcpUrl + ".", null);
    }
}
