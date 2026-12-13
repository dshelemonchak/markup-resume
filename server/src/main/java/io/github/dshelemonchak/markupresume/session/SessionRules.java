package io.github.dshelemonchak.markupresume.session;

import java.time.Duration;
import java.time.Instant;

/** When a session has ended and when its activity is worth a write. */
final class SessionRules {

    static final Duration LIFETIME = Duration.ofDays(30);
    static final Duration IDLE_TIMEOUT = Duration.ofDays(7);
    static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);
    /** How long an ended session is kept before it is deleted, as in the Node app (ENDED_RECORD_RETENTION_MS). */
    static final Duration ENDED_RETENTION = Duration.ofDays(7);

    private SessionRules() {}

    static Instant idleCutoff(Instant now) {
        return now.minus(IDLE_TIMEOUT);
    }

    static boolean needsTouch(Session session, Instant now) {
        return !session.getLastSeenAt().isAfter(now.minus(TOUCH_INTERVAL));
    }
}
