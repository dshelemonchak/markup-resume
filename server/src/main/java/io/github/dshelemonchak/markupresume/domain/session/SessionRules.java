package io.github.dshelemonchak.markupresume.domain.session;

import java.time.Duration;
import java.time.Instant;

/** When a session has ended and when its activity is worth a write. */
public final class SessionRules {

    public static final Duration IDLE_TIMEOUT = Duration.ofDays(7);
    public static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

    private SessionRules() {}

    public static Instant idleCutoff(Instant now) {
        return now.minus(IDLE_TIMEOUT);
    }

    public static boolean needsTouch(Session session, Instant now) {
        return !session.lastSeenAt().isAfter(now.minus(TOUCH_INTERVAL));
    }
}
