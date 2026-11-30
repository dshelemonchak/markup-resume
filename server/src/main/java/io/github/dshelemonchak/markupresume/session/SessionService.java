package io.github.dshelemonchak.markupresume.session;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The user behind a session cookie, or none. Signing in and out stays in the Node app. */
@Service
public class SessionService {

    private final SessionRepository sessions;
    private final Clock clock;

    SessionService(SessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    /**
     * The user of a live session. Activity is recorded at most every five minutes, by changing the managed entity:
     * the transaction writes it on commit.
     */
    @Transactional
    public Optional<CurrentUser> resolve(String sessionToken) {
        Optional<byte[]> hash = sessionToken == null ? Optional.empty() : SessionTokens.hash(sessionToken);
        if (hash.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<Session> session = sessions.findActive(hash.get(), now, SessionRules.idleCutoff(now));
        session.filter(live -> SessionRules.needsTouch(live, now)).ifPresent(live -> live.touch(now));
        return session.map(Session::getUser).map(CurrentUser::of);
    }
}
