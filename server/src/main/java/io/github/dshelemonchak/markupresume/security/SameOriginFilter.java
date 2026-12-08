package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/** A request that changes state must come from the app's own pages: the CSRF check of the Node app's cookies.ts. */
class SameOriginFilter extends OncePerRequestFilter {

    private final String appOrigin;

    SameOriginFilter(String appOrigin) {
        this.appOrigin = appOrigin;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getMethod().equals("GET")
                || request.getMethod().equals("HEAD")
                || appOrigin.equals(request.getHeader("Origin"))) {
            chain.doFilter(request, response);
            return;
        }
        JsonErrors.refuse(response, HttpStatus.FORBIDDEN.value(), "forbidden-origin");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/v1/")
                && !request.getRequestURI().startsWith("/auth/")
                && !request.getRequestURI().equals("/oauth/authorize");
    }
}
