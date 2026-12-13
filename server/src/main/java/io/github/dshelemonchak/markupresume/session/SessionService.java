package io.github.dshelemonchak.markupresume.session;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.User;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sessions from signing in to signing out, and the user behind a session cookie. */
@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final Clock clock;

    SessionService(SessionRepository sessionRepository, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    /** A session begun on sign-in: the token for the cookie, which is stored only as its hash. */
    public record StartedSession(String token, Instant expiresAt) {}

    /**
     * A new session for this user. A new one on every sign-in, so a session id planted before sign-in is never
     * upgraded (session fixation).
     */
    @Transactional
    public StartedSession start(User user) {
        String token = SessionTokens.newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(SessionRules.LIFETIME);
        sessionRepository.save(
                new Session(UUID.randomUUID(), SessionTokens.hash(token).orElseThrow(), now, expiresAt, user));
        return new StartedSession(token, expiresAt);
    }

    /** Ends the session behind a cookie on the server, not only in this browser. */
    @Transactional
    public void end(String sessionToken) {
        if (sessionToken != null) {
            SessionTokens.hash(sessionToken).ifPresent(sessionRepository::deleteByTokenHash);
        }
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
        Optional<Session> session = sessionRepository.findActive(hash.get(), now, SessionRules.idleCutoff(now));
        session.filter(live -> SessionRules.needsTouch(live, now)).ifPresent(live -> live.touch(now));
        return session.map(Session::getUser).map(CurrentUser::of);
    }

    /** Deletes the sessions that ended, by expiry or idleness, more than {@link SessionRules#ENDED_RETENTION} ago. */
    // On the hour rather than at start: a starting context, tests with mocked repositories included, runs nothing.
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void deleteEnded() {
        Instant now = clock.instant();
        sessionRepository.deleteEnded(
                now.minus(SessionRules.ENDED_RETENTION),
                SessionRules.idleCutoff(now).minus(SessionRules.ENDED_RETENTION));
    }
}
