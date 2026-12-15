package io.github.dshelemonchak.markupresume.signin;

import static java.util.stream.Collectors.toUnmodifiableSet;

import io.github.dshelemonchak.markupresume.session.SessionService;
import io.github.dshelemonchak.markupresume.session.SessionService.StartedSession;
import io.github.dshelemonchak.markupresume.user.GitHubAccount;
import io.github.dshelemonchak.markupresume.user.User;
import io.github.dshelemonchak.markupresume.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.oauth2.client.OAuth2LoginConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/**
 * Sign-in with GitHub (ADR-0027), as the Node app's /auth routes do it:
 *
 * <pre>
 *   GET /auth/github[?returnTo=/oauth/authorize…]  redirects to GitHub
 *   GET /auth/github/callback                      GitHub's redirect back: starts a session, sets its cookie
 * </pre>
 *
 * Spring Security's oauth2Login does the OAuth part; what is ours is keeping no HttpSession and what follows.
 */
@Component
public class GitHubSignIn implements Customizer<OAuth2LoginConfigurer<HttpSecurity>> {

    private static final Logger log = LoggerFactory.getLogger(GitHubSignIn.class);

    private static final String START_PATH = "/auth/github";
    private static final String SIGN_IN_FAILED = "/?signIn=failed";
    private static final String SIGN_IN_NOT_ALLOWED = "/?signIn=not-allowed";
    private static final String SIGN_IN_CLOSED = "/?signIn=closed";
    private static final String ANYONE = "*";

    private final ClientRegistrationRepository clientRegistrationRepository;
    private final UserService userService;
    private final SessionService sessionService;
    /**
     * The GitHub ids that may sign in; empty lets anyone in on a local run, {@code *} anyone anywhere. Others are
     * turned away before a user is created.
     */
    private final Set<String> allowedGitHubIds;

    GitHubSignIn(
            ClientRegistrationRepository clientRegistrationRepository,
            UserService userService,
            SessionService sessionService,
            @Value("${markup.allowed-github-ids}") String allowedGitHubIds,
            @Value("${markup.app-origin}") String appOrigin) {
        this.clientRegistrationRepository = clientRegistrationRepository;
        this.userService = userService;
        this.sessionService = sessionService;
        this.allowedGitHubIds = Arrays.stream(allowedGitHubIds.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .collect(toUnmodifiableSet());
        if (this.allowedGitHubIds.isEmpty() && appOrigin.startsWith("https://")) {
            throw new IllegalStateException(
                    "ALLOWED_GITHUB_IDS is not set: a hosted app (https APP_ORIGIN) lets in only the GitHub ids it lists, or * for anyone");
        }
    }

    boolean mayJoin(String gitHubId) {
        return allowedGitHubIds.isEmpty() || allowedGitHubIds.contains(ANYONE) || allowedGitHubIds.contains(gitHubId);
    }

    @Override
    public void customize(OAuth2LoginConfigurer<HttpSecurity> login) {
        login.authorizationEndpoint(start -> start.authorizationRequestResolver(startsOnlyAtStartPath())
                        .authorizationRequestRepository(
                                new CookieAuthorizationRequestRepository(clientRegistrationRepository)))
                .redirectionEndpoint(callback -> callback.baseUri("/auth/*/callback"))
                .authorizedClientRepository(new NoAuthorizedClients())
                .successHandler(this::signedIn)
                .failureHandler(this::failed);
    }

    /**
     * The default resolver takes any /auth/{name} for a provider's start and answers 500 for a name it does not know,
     * POST /auth/logout among them.
     */
    private OAuth2AuthorizationRequestResolver startsOnlyAtStartPath() {
        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(clientRegistrationRepository, "/auth");
        return new OAuth2AuthorizationRequestResolver() {
            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                return request.getRequestURI().equals(START_PATH) ? resolver.resolve(request) : null;
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
                return resolver.resolve(request, registrationId);
            }
        };
    }

    /** GitHub has said who signed in: finds or creates that user and starts a new session. */
    private void signedIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        Optional<String> returnTo = SignInCookies.returnTo(request);
        clearSignInCookies(response);
        OAuth2User gitHubUser = (OAuth2User) authentication.getPrincipal();
        String gitHubId = String.valueOf(gitHubUser.<Object>getAttribute("id"));
        if (!mayJoin(gitHubId)) {
            log.info("GitHub user {} is not on the allowlist", gitHubId);
            response.sendRedirect(SIGN_IN_NOT_ALLOWED);
            return;
        }
        String name = gitHubUser.getAttribute("name");
        // Without a profile name, the login is what the user is known by on GitHub.
        GitHubAccount account = new GitHubAccount(
                gitHubId, name != null ? name : gitHubUser.getAttribute("login"), gitHubUser.getAttribute("email"));
        StartedSession session;
        try {
            Optional<User> signedIn = userService.findOrCreate(account);
            if (signedIn.isEmpty()) {
                log.info("GitHub user {} turned away: the user limit is reached", gitHubId);
                response.sendRedirect(SIGN_IN_CLOSED);
                return;
            }
            User user = signedIn.get();
            session = sessionService.start(user);
            log.info("GitHub user {} signed in as user {}", gitHubId, user.getId());
        } catch (RuntimeException failure) {
            log.error("Signing in with GitHub failed", failure);
            response.sendRedirect(SIGN_IN_FAILED);
            return;
        }
        response.addHeader(
                HttpHeaders.SET_COOKIE, SignInCookies.session(session).toString());
        response.sendRedirect(returnTo.orElse("/"));
    }

    /**
     * Cancelled on GitHub, a forged or stale callback, GitHub refusing the code or not answering: a failed sign-in for
     * the user, never a 500.
     */
    private void failed(HttpServletRequest request, HttpServletResponse response, AuthenticationException failure)
            throws IOException {
        log.warn("Signing in with GitHub failed: {}", failure.toString());
        clearSignInCookies(response);
        response.sendRedirect(SIGN_IN_FAILED);
    }

    private static void clearSignInCookies(HttpServletResponse response) {
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                SignInCookies.cleared(SignInCookies.STATE).toString());
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                SignInCookies.cleared(SignInCookies.CODE_VERIFIER).toString());
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                SignInCookies.cleared(SignInCookies.RETURN_TO).toString());
    }
}
