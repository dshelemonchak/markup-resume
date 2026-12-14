package io.github.dshelemonchak.markupresume.resume;

import java.time.Instant;
import java.util.UUID;

record ResumeListRow(UUID id, String slug, String title, int revision, Instant updatedAt, Instant pinnedAt) {}
