package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/** What a request without a live session gets: 401 {"error":"unauthenticated"}, as in the Node app. */
class UnauthenticatedEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException reason)
            throws IOException {
        JsonErrors.refuse(response, HttpStatus.UNAUTHORIZED.value(), "unauthenticated");
    }
}
