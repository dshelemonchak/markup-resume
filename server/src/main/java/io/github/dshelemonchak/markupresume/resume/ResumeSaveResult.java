package io.github.dshelemonchak.markupresume.resume;

/** What writing the next revision of an existing CV ends in. */
public sealed interface ResumeSaveResult extends ResumeEditResult
        permits ResumeSaveResult.Saved,
                ResumeSaveResult.Unchanged,
                ResumeSaveResult.NotFound,
                ResumeSaveResult.UnknownRevision,
                ResumeRejection,
                ResumeLimitReached {

    /** {@code basedOnCurrent} is false when an older revision was the base: the newer ones are not in this one. */
    record Saved(String slug, int number, int basedOn, boolean basedOnCurrent) implements ResumeSaveResult {}

    record Unchanged(int number) implements ResumeSaveResult {}

    record NotFound() implements ResumeSaveResult {}

    record UnknownRevision() implements ResumeSaveResult {}
}
