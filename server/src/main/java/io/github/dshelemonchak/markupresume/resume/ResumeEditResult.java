package io.github.dshelemonchak.markupresume.resume;

public sealed interface ResumeEditResult permits ResumeSaveResult, ResumeEditResult.Conflict {

    record Conflict(int current, RevisionAuthor author) implements ResumeEditResult {}
}
