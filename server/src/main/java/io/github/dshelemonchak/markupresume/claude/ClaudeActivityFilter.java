package io.github.dshelemonchak.markupresume.claude;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tells {@link ClaudeSessions} what an authenticated MCP request was, after the MCP server has answered it: the
 * handshake names the client, a tool call is activity, anything else shows the client is still there. The body is
 * cached as the MCP server reads it, so it is read only once.
 */
public class ClaudeActivityFilter extends OncePerRequestFilter {

    public static final int MAX_BODY_BYTES = 4 * ResumeService.MAX_DOCUMENT_BYTES;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ClaudeSessions claudeSessions;

    public ClaudeActivityFilter(ClaudeSessions claudeSessions) {
        this.claudeSessions = claudeSessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            JsonErrors.refuse(response, 413, "payload-too-large");
            return;
        }
        BoundedRequest cached = new BoundedRequest(request);
        ContentCachingResponseWrapper held = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(cached, held);
        } catch (ServletException | IOException | RuntimeException failed) {
            if (!cached.overflowed) {
                throw failed;
            }
        }
        if (cached.overflowed) {
            held.reset();
            JsonErrors.refuse(held, 413, "payload-too-large");
        }
        held.copyBodyToResponse();
        if (cached.overflowed) {
            return;
        }
        if (caller == null || !(caller.getPrincipal() instanceof CurrentUser user)) {
            return;
        }
        // Hosted, the authorization of the token (see McpSecurity); in a local run there is none.
        String connection =
                caller.getDetails() instanceof String authorization ? authorization : ClaudeSessions.LOCAL_CONNECTION;
        JsonNode message;
        try {
            message = JSON.readTree(cached.getContentAsByteArray());
        } catch (JacksonException notJson) {
            return;
        }
        switch (message.path("method").asString()) {
            case "initialize" -> {
                JsonNode client = message.path("params").path("clientInfo");
                claudeSessions.initialized(
                        user.id(), connection, textOrNull(client.path("name")), textOrNull(client.path("version")));
            }
            case "tools/call" -> claudeSessions.toolCalled(user.id(), connection);
            default -> claudeSessions.seen(user.id(), connection);
        }
    }

    private static final class BoundedRequest extends ContentCachingRequestWrapper {

        private boolean overflowed;

        BoundedRequest(HttpServletRequest request) {
            super(request, MAX_BODY_BYTES);
        }

        @Override
        protected void handleContentOverflow(int contentCacheLimit) {
            overflowed = true;
            throw new IllegalStateException("The request body is over " + contentCacheLimit + " bytes");
        }
    }

    private static String textOrNull(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }
}
