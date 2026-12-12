package io.github.dshelemonchak.markupresume.claude;

import io.github.dshelemonchak.markupresume.events.LiveEvents;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The Claude clients that use each user's MCP now, held in memory. MCP over HTTP keeps no connection (ADR-0023), so
 * a client counts as connected while it sends requests, and is forgotten after {@link #IDLE} without one. Every
 * change the UI shows is announced on the user's event stream as "claude-changed".
 */
@Component
public class ClaudeSessions {

    static final Duration IDLE = Duration.ofMinutes(15);

    /** Shown until the client's handshake is seen, e.g. for calls that come after a restart of this server. */
    private static final String UNKNOWN_CLIENT = "Claude";

    private final Map<Key, Entry> sessions = new ConcurrentHashMap<>();
    private final LiveEvents liveEvents;
    private final Clock clock;

    ClaudeSessions(LiveEvents liveEvents, Clock clock) {
        this.liveEvents = liveEvents;
        this.clock = clock;
    }

    /** One client of one user: {@code connection} tells apart the clients of the same user. */
    private record Key(UUID userId, String connection) {}

    private record Entry(
            String client, String version, Instant connectedAt, Instant lastActivityAt, Instant lastSeenAt) {

        /** What the UI shows: everything but when the client was last seen. */
        boolean showsLike(Entry other) {
            return other != null
                    && client.equals(other.client)
                    && Objects.equals(version, other.version)
                    && Objects.equals(lastActivityAt, other.lastActivityAt);
        }
    }

    /** The MCP handshake: which client it is. */
    public void initialized(UUID userId, String connection, String client, String version) {
        update(
                userId,
                connection,
                entry -> new Entry(
                        client == null ? UNKNOWN_CLIENT : client,
                        version,
                        entry.connectedAt(),
                        entry.lastActivityAt(),
                        entry.lastSeenAt()));
    }

    /** A tool call: the time the UI shows as "last used". */
    public void toolCalled(UUID userId, String connection) {
        update(
                userId,
                connection,
                entry -> new Entry(
                        entry.client(), entry.version(), entry.connectedAt(), entry.lastSeenAt(), entry.lastSeenAt()));
    }

    /** Any other request: the client is still there. */
    public void seen(UUID userId, String connection) {
        update(userId, connection, UnaryOperator.identity());
    }

    /** The user's clients, the longest connected first. */
    public List<ClaudeSession> list(UUID userId) {
        return sessions.entrySet().stream()
                .filter(session -> session.getKey().userId().equals(userId))
                .map(session -> new ClaudeSession(
                        session.getKey().connection(),
                        session.getValue().client(),
                        session.getValue().version(),
                        session.getValue().connectedAt(),
                        session.getValue().lastActivityAt()))
                .sorted(Comparator.comparing(ClaudeSession::connectedAt))
                .toList();
    }

    @Scheduled(fixedRate = 60_000)
    void forgetIdle() {
        Instant idleSince = clock.instant().minus(IDLE);
        sessions.forEach((key, entry) -> {
            if (entry.lastSeenAt().isBefore(idleSince) && sessions.remove(key, entry)) {
                liveEvents.claudeChanged(key.userId());
            }
        });
    }

    /** Applies the change to the session, new or known, as seen now; tells the UI when what it shows changed. */
    private void update(UUID userId, String connection, UnaryOperator<Entry> change) {
        Instant now = clock.instant();
        Key key = new Key(userId, connection);
        // Read apart from the update: two requests at once may both announce, which costs the UI one reload.
        Entry before = sessions.get(key);
        Entry after = sessions.compute(key, (same, known) -> {
            Entry seen = known == null
                    ? new Entry(UNKNOWN_CLIENT, null, now, null, now)
                    : new Entry(known.client(), known.version(), known.connectedAt(), known.lastActivityAt(), now);
            return change.apply(seen);
        });
        if (!after.showsLike(before)) {
            liveEvents.claudeChanged(userId);
        }
    }
}
