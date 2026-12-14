package io.github.dshelemonchak.markupresume.resume;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/** One CV in the owner's list; the revision is the number of its current one. */
public record ResumeSummary(
        String slug, String title, int revision, Instant updatedAt, boolean pinned, List<String> tags) {

    static ResumeSummary of(Resume resume, int revision) {
        return new ResumeSummary(
                resume.getSlug(),
                resume.getTitle(),
                revision,
                resume.getUpdatedAt(),
                resume.isPinned(),
                labelsOf(resume.getTags()));
    }

    static List<String> labelsOf(Collection<Tag> tags) {
        return tags.stream().sorted().map(Tag::label).toList();
    }
}
