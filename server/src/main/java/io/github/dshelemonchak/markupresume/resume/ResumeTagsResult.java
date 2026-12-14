package io.github.dshelemonchak.markupresume.resume;

import java.util.List;

public sealed interface ResumeTagsResult {

    record Empty() implements ResumeTagsResult {}

    record DuplicateSlug(String slug) implements ResumeTagsResult {}

    record InvalidSlug(String slug) implements ResumeTagsResult {}

    record NotFound(String slug) implements ResumeTagsResult {}

    record UnknownTag(String tag) implements ResumeTagsResult {}

    record Replaced(List<ResumeSummary> resumes) implements ResumeTagsResult {}
}
