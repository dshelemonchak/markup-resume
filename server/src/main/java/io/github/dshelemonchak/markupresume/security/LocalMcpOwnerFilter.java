package io.github.dshelemonchak.markupresume.security;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * MCP in a local run (ADR-0028), as the Node app's localGate in mcp-http.ts: only a client on this machine, acting
 * for the owner named by OWNER_GITHUB_ID. The Claude apps open sign-in pages over https only, which a local server
 * does not have. The owner is looked up on every request, so a first sign-in in the UI needs no restart.
 */
class LocalMcpOwnerFilter extends OncePerRequestFilter {

    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private static final String HOW_TO_SET = "Set OWNER_GITHUB_ID to your GitHub user id (the \"id\" in"
            + " https://api.github.com/users/<login>) and sign in once in the UI with that account.";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final UserService userService;
    private final String ownerGitHubId;

    LocalMcpOwnerFilter(UserService userService, String ownerGitHubId) {
        this.userService = userService;
        this.ownerGitHubId = ownerGitHubId;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Blocks web pages that reach the local server through DNS rebinding, or from another origin. Other machines
        // are kept out by publishing the port on 127.0.0.1 only (compose.yaml).
        String origin = request.getHeader("Origin");
        if (!isLoopback("http://" + request.getHeader("Host")) || (origin != null && !isLoopback(origin))) {
            JsonErrors.refuse(response, HttpStatus.FORBIDDEN.value(), "forbidden");
            return;
        }
        if (ownerGitHubId.isBlank()) {
            unavailable(response, "OWNER_GITHUB_ID is not set. " + HOW_TO_SET);
            return;
        }
        Optional<CurrentUser> owner = userService.findByGitHubId(ownerGitHubId);
        if (owner.isEmpty()) {
            unavailable(response, "Nobody has signed in with GitHub user " + ownerGitHubId + " yet. " + HOW_TO_SET);
            return;
        }
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(owner.get(), null, List.of()));
        chain.doFilter(request, response);
    }

    static boolean isLoopback(String url) {
        try {
            return LOOPBACK_HOSTS.contains(URI.create(url).getHost());
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    /** 503 with what to do, as the Node app answers it. */
    private static void unavailable(HttpServletResponse response, String reason) throws IOException {
        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        JSON.writeValue(response.getWriter(), new Unavailable("mcp-unavailable", reason));
    }

    record Unavailable(String error, String reason) {}
}
