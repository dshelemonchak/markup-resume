package io.github.dshelemonchak.markupresume.resume;

import java.util.List;

/**
 * Why a document may not be stored, whether it was sent for a new CV or for an existing one. These are the checks
 * that need no database, so they answer the same way for both.
 */
public sealed interface ResumeRejection extends CheckedResumeDocument, ResumeSaveResult, ResumeCreateResult {

    record InvalidSlug() implements ResumeRejection {}

    record TooLarge(int bytes, int limitBytes) implements ResumeRejection {}

    record InvalidDocument(List<ResumeProblem> problems) implements ResumeRejection {}
}
