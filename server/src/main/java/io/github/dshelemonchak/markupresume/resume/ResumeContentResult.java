package io.github.dshelemonchak.markupresume.resume;

public sealed interface ResumeContentResult {

    record Found(String json, int number, int current, RevisionAuthor author) implements ResumeContentResult {}

    record InvalidSlug() implements ResumeContentResult {}

    record NotFound() implements ResumeContentResult {}
}
