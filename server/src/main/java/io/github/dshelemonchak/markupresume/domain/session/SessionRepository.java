package io.github.dshelemonchak.markupresume.domain.session;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Port: the sign-in sessions the Node app creates, found by the SHA-256 hash of their token (ADR-0027). */
public interface SessionRepository {

    Optional<Session> findActive(byte[] tokenHash, Instant now, Instant idleSince);

    void touch(UUID id, Instant at);
}
