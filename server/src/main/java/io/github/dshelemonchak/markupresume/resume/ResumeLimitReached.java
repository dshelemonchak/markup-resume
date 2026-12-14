package io.github.dshelemonchak.markupresume.resume;

import java.time.Duration;

public sealed interface ResumeLimitReached extends ResumeSaveResult, ResumeCreateResult {

    record TooManyResumes(int limit) implements ResumeLimitReached {}

    record TooManyRevisions(int limit) implements ResumeLimitReached {}

    record StorageFull(long usedBytes, long limitBytes) implements ResumeLimitReached {}

    record RateLimited(Duration retryAfter) implements ResumeLimitReached {}

    record Busy(Duration retryAfter) implements ResumeLimitReached {}
}
