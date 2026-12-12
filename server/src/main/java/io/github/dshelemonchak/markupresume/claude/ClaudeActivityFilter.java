package io.github.dshelemonchak.markupresume.claude;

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
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tells {@link ClaudeSessions} what an authenticated MCP request was, after the MCP server has answered it: the
 * handshake names the client, a tool call is activity, anything else shows the client is still there. The body is
 * cached as the MCP server reads it, so it is read only once.
 */
public class ClaudeActivityFilter extends OncePerRequestFilter {

    /** shortcut: one connection per user in a local run, so two local clients show as one; hosted ones differ. */
    static final String LOCAL_CONNECTION = "local";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ClaudeSessions claudeSessions;

    public ClaudeActivityFilter(ClaudeSessions claudeSessions) {
        this.claudeSessions = claudeSessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        ContentCachingRequestWrapper cached = new ContentCachingRequestWrapper(request, Integer.MAX_VALUE);
        chain.doFilter(cached, response);
        if (caller == null || !(caller.getPrincipal() instanceof CurrentUser user)) {
            return;
        }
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
                        user.id(),
                        LOCAL_CONNECTION,
                        textOrNull(client.path("name")),
                        textOrNull(client.path("version")));
            }
            case "tools/call" -> claudeSessions.toolCalled(user.id(), LOCAL_CONNECTION);
            default -> claudeSessions.seen(user.id(), LOCAL_CONNECTION);
        }
    }

    private static String textOrNull(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }
}
