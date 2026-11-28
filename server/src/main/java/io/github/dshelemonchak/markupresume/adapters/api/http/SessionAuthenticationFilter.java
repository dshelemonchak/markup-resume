package io.github.dshelemonchak.markupresume.adapters.api.http;

import io.github.dshelemonchak.markupresume.app.signin.ResolveSession;
import io.github.dshelemonchak.markupresume.domain.session.Session;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authentication from the session cookie the Node app set; without a live session the request stays anonymous. */
class SessionAuthenticationFilter extends OncePerRequestFilter {

    static final String SESSION_COOKIE = "__Host-session";

    private final ResolveSession resolveSession;

    SessionAuthenticationFilter(ResolveSession resolveSession) {
        this.resolveSession = resolveSession;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Session> session = resolveSession.resolve(sessionToken(request).orElse(null));
        if (session.isPresent()) {
            SecurityContextHolder.getContext().setAuthentication(new SessionAuthentication(session.get()));
        }
        // Clearing the context here would turn the 401 into a 403; SecurityContextHolderFilter clears it.
        chain.doFilter(request, response);
    }

    private static Optional<String> sessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> cookie.getName().equals(SESSION_COOKIE))
                .map(Cookie::getValue)
                .findFirst();
    }
}
