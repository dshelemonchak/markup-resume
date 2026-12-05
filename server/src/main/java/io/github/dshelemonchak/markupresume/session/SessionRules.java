package io.github.dshelemonchak.markupresume.session;

import java.time.Duration;
import java.time.Instant;

/** When a session has ended and when its activity is worth a write. */
final class SessionRules {

    static final Duration LIFETIME = Duration.ofDays(30);
    static final Duration IDLE_TIMEOUT = Duration.ofDays(7);
    static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

    private SessionRules() {}

    static Instant idleCutoff(Instant now) {
        return now.minus(IDLE_TIMEOUT);
    }

    static boolean needsTouch(Session session, Instant now) {
        return !session.getLastSeenAt().isAfter(now.minus(TOUCH_INTERVAL));
    }
}
