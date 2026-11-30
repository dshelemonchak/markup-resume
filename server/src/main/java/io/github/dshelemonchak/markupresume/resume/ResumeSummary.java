package io.github.dshelemonchak.markupresume.resume;

import java.time.Instant;

/** One CV in the owner's list; the revision is the number of its current one. */
public record ResumeSummary(String slug, String title, int revision, Instant updatedAt, boolean pinned) {

    static ResumeSummary of(Resume resume) {
        return new ResumeSummary(
                resume.getSlug(),
                resume.getTitle(),
                resume.getCurrentRevision().getNumber(),
                resume.getUpdatedAt(),
                resume.isPinned());
    }
}
