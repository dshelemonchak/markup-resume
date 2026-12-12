package io.github.dshelemonchak.markupresume.claude;

import io.github.dshelemonchak.markupresume.events.LiveEvents;
import io.github.dshelemonchak.markupresume.oauth.OAuthConnections;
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
import java.util.stream.Stream;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The Claude clients connected to each user's MCP. MCP over HTTP keeps no connection (ADR-0023), so:
 *
 * <ul>
 *   <li>hosted, a client is connected while its OAuth authorization lives ({@link OAuthConnections});
 *   <li>in a local run, which has no OAuth, while it sends requests, and is forgotten after {@link #IDLE}.
 * </ul>
 *
 * What the requests tell, the client's name from the handshake and its last tool call, is held in memory by
 * connection: the authorization's id, or {@link #LOCAL_CONNECTION}. Every change the UI shows is announced on the
 * user's event stream as "claude-changed".
 */
@Component
public class ClaudeSessions {

    /** shortcut: one connection per user in a local run, so two local clients show as one; hosted ones differ. */
    public static final String LOCAL_CONNECTION = "local";

    static final Duration IDLE = Duration.ofMinutes(15);

    /** Shown when neither the handshake nor the client's registration named it. */
    private static final String UNKNOWN_CLIENT = "Claude";

    private final Map<Key, Entry> sessions = new ConcurrentHashMap<>();
    private final OAuthConnections oauthConnections;
    private final LiveEvents liveEvents;
    private final Clock clock;

    ClaudeSessions(OAuthConnections oauthConnections, LiveEvents liveEvents, Clock clock) {
        this.oauthConnections = oauthConnections;
        this.liveEvents = liveEvents;
        this.clock = clock;
    }

    private record Key(UUID userId, String connection) {}

    /** {@code client} is null until the handshake is seen, e.g. for calls after a restart of this server. */
    private record Entry(
            String client, String version, Instant connectedAt, Instant lastActivityAt, Instant lastSeenAt) {

        /** What the UI shows: everything but when the client was last seen. */
        boolean showsLike(Entry other) {
            return other != null
                    && Objects.equals(client, other.client)
                    && Objects.equals(version, other.version)
                    && Objects.equals(lastActivityAt, other.lastActivityAt);
        }
    }

    /** The MCP handshake: which client it is. */
    public void initialized(UUID userId, String connection, String client, String version) {
        update(
                userId,
                connection,
                entry -> new Entry(client, version, entry.connectedAt(), entry.lastActivityAt(), entry.lastSeenAt()));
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
        Stream<ClaudeSession> hosted = oauthConnections.live(userId).stream().map(connection -> {
            Entry entry = sessions.get(new Key(userId, connection.id()));
            String client = entry != null && entry.client() != null ? entry.client() : connection.clientName();
            return new ClaudeSession(
                    connection.id(),
                    client == null ? UNKNOWN_CLIENT : client,
                    entry == null ? null : entry.version(),
                    connection.connectedAt(),
                    entry == null ? null : entry.lastActivityAt());
        });
        Entry local = sessions.get(new Key(userId, LOCAL_CONNECTION));
        Stream<ClaudeSession> localRun = local == null
                ? Stream.empty()
                : Stream.of(new ClaudeSession(
                        LOCAL_CONNECTION,
                        local.client() == null ? UNKNOWN_CLIENT : local.client(),
                        local.version(),
                        local.connectedAt(),
                        local.lastActivityAt()));
        return Stream.concat(hosted, localRun)
                .sorted(Comparator.comparing(ClaudeSession::connectedAt))
                .toList();
    }

    /** Hosted entries stay: their authorization says whether the client is connected, they only add to it. */
    @Scheduled(fixedRate = 60_000)
    void forgetIdle() {
        Instant idleSince = clock.instant().minus(IDLE);
        sessions.forEach((key, entry) -> {
            if (key.connection().equals(LOCAL_CONNECTION)
                    && entry.lastSeenAt().isBefore(idleSince)
                    && sessions.remove(key, entry)) {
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
                    ? new Entry(null, null, now, null, now)
                    : new Entry(known.client(), known.version(), known.connectedAt(), known.lastActivityAt(), now);
            return change.apply(seen);
        });
        if (!after.showsLike(before)) {
            liveEvents.claudeChanged(userId);
        }
    }
}
