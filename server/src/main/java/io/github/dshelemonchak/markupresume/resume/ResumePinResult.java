package io.github.dshelemonchak.markupresume.resume;

/** What pinning or unpinning a CV ends in. */
public sealed interface ResumePinResult {

    record Pinned(boolean pinned) implements ResumePinResult {}

    record NotFound() implements ResumePinResult {}

    record InvalidSlug() implements ResumePinResult {}
}
