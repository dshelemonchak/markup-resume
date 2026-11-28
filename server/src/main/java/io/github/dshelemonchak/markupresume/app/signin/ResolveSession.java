package io.github.dshelemonchak.markupresume.app.signin;

import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.session.SessionRepository;
import io.github.dshelemonchak.markupresume.domain.session.SessionRules;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/** The session behind a session cookie, or none. Signing in and out stays in the Node app. */
public final class ResolveSession {

    private final SessionRepository sessions;
    private final Clock clock;

    public ResolveSession(SessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    public Optional<Session> resolve(String sessionToken) {
        Optional<byte[]> hash = sessionToken == null ? Optional.empty() : SessionTokens.hash(sessionToken);
        if (hash.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<Session> session = sessions.findActive(hash.get(), now, SessionRules.idleCutoff(now));
        if (session.isPresent() && SessionRules.needsTouch(session.get(), now)) {
            sessions.touch(session.get().id(), now);
        }
        return session;
    }
}
