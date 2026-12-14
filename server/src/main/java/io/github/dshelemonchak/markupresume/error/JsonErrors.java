package io.github.dshelemonchak.markupresume.error;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** The error bodies the UI reads, in the Node app's shape: a short code in {@code error}, and nothing else. */
public final class JsonErrors {

    private static final MediaType CONTENT_TYPE = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);

    /** Named codes for the errors no route asks for; the rest are told apart by the class of the status. */
    private static final Map<Integer, String> CODES = Map.of(
            400, "invalid-request",
            403, "forbidden",
            404, "not-found",
            405, "method-not-allowed");

    private JsonErrors() {}

    public static void refuse(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"error\":\"" + error + "\"}");
    }

    /**
     * A body of the route's own, where the status alone does not say what happened. A record, so the keys come out
     * in the order they are written in: Map.of keeps none, and its iteration order changes between JVM runs.
     */
    public static ResponseEntity<Object> response(int status, Object body) {
        return ResponseEntity.status(status)
                .contentType(CONTENT_TYPE)
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    public static ResponseEntity<Object> response(int status, Object body, HttpHeaders headers) {
        return ResponseEntity.status(status)
                .headers(headers)
                .contentType(CONTENT_TYPE)
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    public static ResponseEntity<Object> response(int status) {
        return response(HttpStatusCode.valueOf(status), null);
    }

    public static ResponseEntity<Object> response(HttpStatusCode status, HttpHeaders headers) {
        return ResponseEntity.status(status)
                .headers(headers)
                .contentType(CONTENT_TYPE)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("error", codeFor(status)));
    }

    private static String codeFor(HttpStatusCode status) {
        String code = CODES.get(status.value());
        if (code != null) {
            return code;
        }
        return status.is4xxClientError() ? "invalid-request" : "internal-error";
    }
}
