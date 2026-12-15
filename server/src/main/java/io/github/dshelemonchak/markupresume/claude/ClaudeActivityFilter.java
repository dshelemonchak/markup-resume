package io.github.dshelemonchak.markupresume.claude;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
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

    public static final Duration MAX_BODY_READ_TIME = Duration.ofSeconds(15);

    public static final int MAX_IN_FLIGHT = 16;

    public static final int MAX_IN_FLIGHT_PER_USER = 4;

    static final String RETRY_WHEN_BUSY_SECONDS = "2";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ClaudeSessions claudeSessions;

    private final Clock clock;

    private final Semaphore inFlight = new Semaphore(MAX_IN_FLIGHT);

    final ConcurrentHashMap<UUID, Integer> inFlightByUser = new ConcurrentHashMap<>();

    public ClaudeActivityFilter(ClaudeSessions claudeSessions) {
        this(claudeSessions, Clock.systemUTC());
    }

    ClaudeActivityFilter(ClaudeSessions claudeSessions, Clock clock) {
        this.claudeSessions = claudeSessions;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        if (isPostWithoutJson(request)) {
            JsonErrors.refuse(response, 415, "unsupported-media-type");
            return;
        }
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            JsonErrors.refuse(response, 413, "payload-too-large");
            return;
        }
        UUID userId = caller != null && caller.getPrincipal() instanceof CurrentUser user ? user.id() : null;
        if (!inFlight.tryAcquire()) {
            refuseBusy(response);
            return;
        }
        try {
            if (userId != null && !tryAcquireFor(userId)) {
                refuseBusy(response);
                return;
            }
            try {
                filterBounded(request, response, chain, caller);
            } finally {
                if (userId != null) {
                    releaseFor(userId);
                }
            }
        } finally {
            inFlight.release();
        }
    }

    private void filterBounded(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain, Authentication caller)
            throws ServletException, IOException {
        BoundedRequest cached = new BoundedRequest(request, clock);
        ContentCachingResponseWrapper held = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(cached, held);
        } catch (ServletException | IOException | RuntimeException failed) {
            if (!cached.overflowed && !cached.timedOut) {
                throw failed;
            }
        }
        if (cached.overflowed) {
            held.reset();
            JsonErrors.refuse(held, 413, "payload-too-large");
        } else if (cached.timedOut) {
            held.reset();
            JsonErrors.refuse(held, 408, "request-timeout");
        }
        held.copyBodyToResponse();
        if (cached.overflowed || cached.timedOut) {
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

    private boolean tryAcquireFor(UUID userId) {
        boolean[] acquired = {false};
        inFlightByUser.compute(userId, (id, count) -> {
            int current = count == null ? 0 : count;
            if (current >= MAX_IN_FLIGHT_PER_USER) {
                return count;
            }
            acquired[0] = true;
            return current + 1;
        });
        return acquired[0];
    }

    private void releaseFor(UUID userId) {
        inFlightByUser.computeIfPresent(userId, (id, count) -> count > 1 ? count - 1 : null);
    }

    private static void refuseBusy(HttpServletResponse response) throws IOException {
        response.setHeader("Retry-After", RETRY_WHEN_BUSY_SECONDS);
        JsonErrors.refuse(response, 503, "busy");
    }

    private static boolean isPostWithoutJson(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return false;
        }
        String contentType = request.getContentType();
        if (contentType == null) {
            return request.getContentLengthLong() != 0;
        }
        try {
            return !MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException unreadable) {
            return true;
        }
    }

    private static final class BoundedRequest extends ContentCachingRequestWrapper {

        private final Clock clock;

        private final Instant deadline;

        private boolean overflowed;

        private boolean timedOut;

        private ServletInputStream deadlineStream;

        BoundedRequest(HttpServletRequest request, Clock clock) {
            super(request, MAX_BODY_BYTES);
            this.clock = clock;
            this.deadline = clock.instant().plus(MAX_BODY_READ_TIME);
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (deadlineStream == null) {
                deadlineStream = new DeadlineInputStream(super.getInputStream());
            }
            return deadlineStream;
        }

        private void checkDeadline() throws IOException {
            if (clock.instant().isAfter(deadline)) {
                timedOut = true;
                throw new IOException("The request body took over " + MAX_BODY_READ_TIME.toSeconds() + " s");
            }
        }

        private final class DeadlineInputStream extends ServletInputStream {

            private final ServletInputStream body;

            DeadlineInputStream(ServletInputStream body) {
                this.body = body;
            }

            @Override
            public int read() throws IOException {
                checkDeadline();
                return body.read();
            }

            @Override
            public int read(byte[] target, int offset, int length) throws IOException {
                checkDeadline();
                return body.read(target, offset, length);
            }

            @Override
            public boolean isFinished() {
                return body.isFinished();
            }

            @Override
            public boolean isReady() {
                return body.isReady();
            }

            @Override
            public void setReadListener(ReadListener listener) {
                body.setReadListener(listener);
            }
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
