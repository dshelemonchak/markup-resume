package io.github.dshelemonchak.markupresume.domain.session;

import io.github.dshelemonchak.markupresume.domain.user.User;
import java.time.Instant;
import java.util.UUID;

/** A signed-in session, as found by the token from its cookie (ADR-0027). */
public record Session(UUID id, User user, Instant lastSeenAt) {}
