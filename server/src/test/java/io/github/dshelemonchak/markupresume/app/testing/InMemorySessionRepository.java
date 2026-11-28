package io.github.dshelemonchak.markupresume.app.testing;

import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.session.SessionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Sessions without Postgres: the rules the SQL applies, in memory, and a record of the writes. */
public class InMemorySessionRepository implements SessionRepository {

    public final List<UUID> touched = new ArrayList<>();

    public final List<Instant> askedIdleSince = new ArrayList<>();

    private final Map<String, Stored> sessions = new HashMap<>();

    public void add(byte[] tokenHash, Session session, Instant expiresAt) {
        sessions.put(HexFormat.of().formatHex(tokenHash), new Stored(session, expiresAt));
    }

    @Override
    public Optional<Session> findActive(byte[] tokenHash, Instant now, Instant idleSince) {
        askedIdleSince.add(idleSince);
        return Optional.ofNullable(sessions.get(HexFormat.of().formatHex(tokenHash)))
                .filter(stored -> stored.expiresAt().isAfter(now))
                .map(Stored::session)
                .filter(session -> !session.lastSeenAt().isBefore(idleSince));
    }

    @Override
    public void touch(UUID id, Instant at) {
        touched.add(id);
        sessions.replaceAll((hash, stored) -> stored.session().id().equals(id)
                ? new Stored(new Session(stored.session().id(), stored.session().user(), at), stored.expiresAt())
                : stored);
    }

    private record Stored(Session session, Instant expiresAt) {}
}
