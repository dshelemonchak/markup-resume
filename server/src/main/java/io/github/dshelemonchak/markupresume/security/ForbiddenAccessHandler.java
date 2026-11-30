package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * What a signed-in request that a rule turns away gets. Without it Spring answers with sendError, which lands on
 * /error, so the body would depend on which dispatch wrote it.
 */
class ForbiddenAccessHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException reason)
            throws IOException {
        JsonErrors.refuse(response, HttpStatus.FORBIDDEN.value(), "forbidden");
    }
}
