package io.github.dshelemonchak.markupresume.claude;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The Claude clients connected now, for the sidebar's status line, as the Node app's GET /api/v1/claude/sessions. */
@RestController
class ClaudeSessionController {

    private final ClaudeSessions claudeSessions;

    ClaudeSessionController(ClaudeSessions claudeSessions) {
        this.claudeSessions = claudeSessions;
    }

    @GetMapping("/api/v1/claude/sessions")
    List<ClaudeSession> sessions(@AuthenticationPrincipal CurrentUser user) {
        return claudeSessions.list(user.id());
    }
}
