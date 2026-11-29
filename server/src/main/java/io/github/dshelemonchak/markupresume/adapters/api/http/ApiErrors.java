package io.github.dshelemonchak.markupresume.adapters.api.http;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error a request can raise inside a controller, in the one shape the UI reads. The base class already maps
 * Spring's own exceptions to statuses; only the body it builds, an RFC 9457 ProblemDetail, is replaced.
 */
@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return JsonErrors.response(status, headers);
    }

    /**
     * Security's own exceptions, which method security raises inside a controller. Handling them here would make
     * them 500; thrown on, they reach ExceptionTranslationFilter, which knows whether the answer is 401 or 403.
     */
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void rethrowForTheFilterToTranslate(RuntimeException refusal) {
        throw refusal;
    }

    /** Anything the base class does not know is a fault of ours: the log keeps it, the answer says nothing. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleAnyOtherFailure(Exception failure, WebRequest request) {
        logger.error("Request to " + request.getDescription(false) + " failed", failure);
        return JsonErrors.response(HttpStatus.INTERNAL_SERVER_ERROR.value());
    }
}
