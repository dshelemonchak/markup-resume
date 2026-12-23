package io.github.dshelemonchak.markupresume.resume;

import java.time.Duration;
import java.util.List;

public sealed interface ResumeDraftRendering {

    record Rendered(String html) implements ResumeDraftRendering {}

    record Invalid(List<ResumeProblem> problems) implements ResumeDraftRendering {}

    record TooLarge(int bytes, int limitBytes) implements ResumeDraftRendering {}

    record RateLimited(Duration retryAfter) implements ResumeDraftRendering {}

    record Busy(Duration retryAfter) implements ResumeDraftRendering {}
}
