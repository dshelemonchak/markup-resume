package io.github.dshelemonchak.markupresume.signin;

import static java.nio.charset.StandardCharsets.UTF_8;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.MessageDigest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.web.util.WebUtils;

/**
 * The started sign-in, kept in short-lived cookies instead of an HttpSession, which this server does not keep. They
 * hold two strings, the state and the PKCE code verifier, and the request is built again from the registration on
 * the callback: nothing from the browser is deserialized.
 */
final class CookieAuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    // shortcut: GitHub is the only provider; take the id from the callback path when a second one comes.
    private static final String GITHUB = "github";

    private final ClientRegistrationRepository clientRegistrationRepository;

    CookieAuthorizationRequestRepository(ClientRegistrationRepository clientRegistrationRepository) {
        this.clientRegistrationRepository = clientRegistrationRepository;
    }

    /** The request this browser started, when the callback carries its state and the browser its code verifier. */
    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String state = request.getParameter(OAuth2ParameterNames.STATE);
        Cookie expected = WebUtils.getCookie(request, SignInCookies.STATE);
        Cookie codeVerifier = WebUtils.getCookie(request, SignInCookies.CODE_VERIFIER);
        // In constant time, so the comparison leaks nothing about the expected state.
        if (state == null
                || expected == null
                || codeVerifier == null
                || !MessageDigest.isEqual(
                        state.getBytes(UTF_8), expected.getValue().getBytes(UTF_8))) {
            return null;
        }
        ClientRegistration gitHub = clientRegistrationRepository.findByRegistrationId(GITHUB);
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(gitHub.getProviderDetails().getAuthorizationUri())
                .clientId(gitHub.getClientId())
                .redirectUri(gitHub.getRedirectUri())
                .scopes(gitHub.getScopes())
                .state(expected.getValue())
                .attributes(attributes -> {
                    attributes.put(OAuth2ParameterNames.REGISTRATION_ID, GITHUB);
                    // The token request sends it to GitHub, which checks it against the challenge it was given.
                    attributes.put(PkceParameterNames.CODE_VERIFIER, codeVerifier.getValue());
                })
                .build();
    }

    /**
     * Signing in starts: the state, the code verifier, and where to go back to if that is safe; an earlier address is
     * dropped.
     */
    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                SignInCookies.state(authorizationRequest.getState()).toString());
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                SignInCookies.codeVerifier(authorizationRequest.getAttribute(PkceParameterNames.CODE_VERIFIER))
                        .toString());
        String returnTo = request.getParameter("returnTo");
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                (returnTo != null && SignInCookies.isSafeReturnTo(returnTo)
                                ? SignInCookies.returnTo(returnTo)
                                : SignInCookies.cleared(SignInCookies.RETURN_TO))
                        .toString());
    }

    /** The cookies themselves are deleted by GitHubSignIn on every callback, whatever its outcome. */
    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request, HttpServletResponse response) {
        return loadAuthorizationRequest(request);
    }
}
