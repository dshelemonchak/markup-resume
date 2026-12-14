package io.github.dshelemonchak.markupresume.resume;

/** What storing a new CV under a new slug ends in. An existing CV is never replaced. */
public sealed interface ResumeCreateResult
        permits ResumeCreateResult.Created, ResumeCreateResult.AlreadyExists, ResumeRejection, ResumeLimitReached {

    record Created() implements ResumeCreateResult {}

    record AlreadyExists() implements ResumeCreateResult {}
}
