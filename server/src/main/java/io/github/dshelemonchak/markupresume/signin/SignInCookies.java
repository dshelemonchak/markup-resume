package io.github.dshelemonchak.markupresume.signin;

import static java.nio.charset.StandardCharsets.UTF_8;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionService.StartedSession;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.ResponseCookie;
import org.springframework.web.util.UriUtils;
import org.springframework.web.util.WebUtils;

/**
 * The cookies of signing in, as the Node app's cookies.ts sets them. __Host-: only this host, only over HTTPS
 * (browsers treat http://localhost as secure), path /. HttpOnly keeps them from scripts; SameSite=Lax keeps them off
 * requests that other sites start, except a top-level navigation such as GitHub's redirect back.
 */
final class SignInCookies {

    /** Ties GitHub's callback to the browser that started signing in (CSRF). */
    static final String STATE = "__Host-sign-in-state";
    /**
     * The PKCE code verifier (RFC 7636): only this browser can finish signing in with the code GitHub returns, even if
     * the code leaks. HttpOnly, so no script on the page reads it.
     */
    static final String CODE_VERIFIER = "__Host-sign-in-verifier";
    /** Where to go after signing in: the OAuth server's consent page, when Claude's connector started it. */
    static final String RETURN_TO = "__Host-sign-in-return";

    private static final Duration SIGN_IN_TIME = Duration.ofMinutes(10);

    private SignInCookies() {}

    static ResponseCookie state(String state) {
        return cookie(STATE, state, SIGN_IN_TIME);
    }

    static ResponseCookie codeVerifier(String codeVerifier) {
        return cookie(CODE_VERIFIER, codeVerifier, SIGN_IN_TIME);
    }

    /** Encoded, as Node's cookie helper does: the address may hold characters a cookie value cannot. */
    static ResponseCookie returnTo(String returnTo) {
        return cookie(RETURN_TO, UriUtils.encode(returnTo, UTF_8), SIGN_IN_TIME);
    }

    static ResponseCookie session(StartedSession session) {
        return cookie(
                SessionAuthenticationFilter.SESSION_COOKIE,
                session.token(),
                Duration.between(Instant.now(), session.expiresAt()));
    }

    static ResponseCookie cleared(String name) {
        return cookie(name, "", Duration.ZERO);
    }

    /** The address to go back to, if the browser holds one and it is still safe. */
    static Optional<String> returnTo(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, RETURN_TO);
        if (cookie == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UriUtils.decode(cookie.getValue(), UTF_8)).filter(SignInCookies::isSafeReturnTo);
        } catch (IllegalArgumentException notEncodedByUs) {
            return Optional.empty();
        }
    }

    /** Only the OAuth server's consent page on this site: anything else would make sign-in an open redirect. */
    static boolean isSafeReturnTo(String address) {
        return address.startsWith("/oauth/authorize?") && !address.contains("\\");
    }

    private static ResponseCookie cookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
