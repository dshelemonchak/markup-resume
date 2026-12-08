package io.github.dshelemonchak.markupresume.oauth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * At most {@code limit} POSTs to one path from one address in each fixed window, counted in this process's memory,
 * as the Node app's rate-limit.ts does: only right for one running instance (ADR-0028, issue #33). The address is
 * the client's, not Caddy's, through server.forward-headers-strategy.
 */
public final class RateLimitFilter extends OncePerRequestFilter {

    /** Above this many addresses counted at once, finished windows are dropped. */
    private static final int SWEEP_AT = 10_000;

    private final String path;
    private final int limit;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    private record Window(int count, long endsAt) {}

    public RateLimitFilter(String path, int limit, Duration window) {
        this.path = path;
        this.limit = limit;
        this.windowMillis = window.toMillis();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getMethod().equals("POST") || !request.getRequestURI().equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        if (windows.size() >= SWEEP_AT) {
            windows.values().removeIf(window -> window.endsAt() <= now);
        }
        Window window = windows.compute(
                request.getRemoteAddr(),
                (address, counted) -> counted == null || counted.endsAt() <= now
                        ? new Window(1, now + windowMillis)
                        : new Window(counted.count() + 1, counted.endsAt()));
        if (window.count() <= limit) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf((window.endsAt() - now + 999) / 1000));
        response.setHeader("Cache-Control", "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getWriter()
                .write(
                        "{\"error\":\"too_many_requests\",\"error_description\":\"Too many requests. Try again later.\"}");
    }
}
