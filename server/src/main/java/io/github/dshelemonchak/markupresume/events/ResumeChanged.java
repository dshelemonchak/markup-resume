package io.github.dshelemonchak.markupresume.events;

import java.util.UUID;

/** A CV of this owner was written, created, pinned or tagged. Published in the transaction, sent after it commits. */
public record ResumeChanged(UUID ownerId) {}
