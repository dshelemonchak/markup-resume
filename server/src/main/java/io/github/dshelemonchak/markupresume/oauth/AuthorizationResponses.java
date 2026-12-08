package io.github.dshelemonchak.markupresume.oauth;

import static java.nio.charset.StandardCharsets.UTF_8;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * Where the authorization endpoint sends the browser. As SAS does it, plus the issuer in {@code iss} (RFC 9207),
 * which the metadata promises; and a page, not a JSON error, when there is no client to send the browser back to.
 */
final class AuthorizationResponses {

    private final String issuer;

    AuthorizationResponses(String issuer) {
        this.issuer = issuer;
    }

    void sendCode(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        OAuth2AuthorizationCodeRequestAuthenticationToken approved =
                (OAuth2AuthorizationCodeRequestAuthenticationToken) authentication;
        UriComponentsBuilder location = UriComponentsBuilder.fromUriString(approved.getRedirectUri());
        addParameter(location, "code", approved.getAuthorizationCode().getTokenValue());
        addParameter(location, "state", approved.getState());
        addParameter(location, "iss", issuer);
        response.sendRedirect(location.build(true).toUriString());
    }

    /**
     * An unknown client or a redirect URI it did not register is shown to the user, never redirected to (RFC 6749
     * §4.1.2.1); any other problem goes back to the client.
     */
    void sendError(HttpServletRequest request, HttpServletResponse response, AuthenticationException failure)
            throws IOException {
        // The authorization endpoint fails with this exception only; SAS's own handler casts it the same way.
        OAuth2AuthorizationCodeRequestAuthenticationException exception =
                (OAuth2AuthorizationCodeRequestAuthenticationException) failure;
        OAuth2AuthorizationCodeRequestAuthenticationToken refused =
                exception.getAuthorizationCodeRequestAuthentication();
        OAuth2Error error = exception.getError();
        if (refused == null || refused.getRedirectUri() == null) {
            boolean badRedirectUri =
                    error.getDescription() != null && error.getDescription().contains("redirect_uri");
            OAuthPages.sendError(
                    response,
                    badRedirectUri
                            ? "The address to return to does not belong to this app, so nothing was sent to it."
                            : "This app is not registered here. Connect again from your MCP client.");
            return;
        }
        UriComponentsBuilder location = UriComponentsBuilder.fromUriString(refused.getRedirectUri());
        addParameter(location, "error", error.getErrorCode());
        addParameter(location, "error_description", error.getDescription());
        addParameter(location, "state", refused.getState());
        addParameter(location, "iss", issuer);
        response.sendRedirect(location.build(true).toUriString());
    }

    private static void addParameter(UriComponentsBuilder location, String name, String value) {
        if (value != null) {
            location.queryParam(name, UriUtils.encode(value, UTF_8));
        }
    }
}
