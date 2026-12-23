package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.ratelimit.FixedWindowCounter;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ResumeDraftRenderer {

    private static final int RENDERS_PER_WINDOW = 120;
    private static final Duration RENDER_WINDOW = Duration.ofMinutes(1);
    private static final Duration WAIT_FOR_RENDER = Duration.ofSeconds(1);
    private static final Duration RETRY_WHEN_BUSY = Duration.ofSeconds(1);

    private final ResumeDocumentValidator validator;
    private final ResumeRenderer resumeRenderer;
    private final FixedWindowCounter<UUID> rendersPerOwner;
    private final Duration waitForRender;
    private final Semaphore renderTurns = new Semaphore(2);

    @Autowired
    ResumeDraftRenderer(ResumeDocumentValidator validator, ResumeRenderer resumeRenderer, Clock clock) {
        this(validator, resumeRenderer, clock, WAIT_FOR_RENDER);
    }

    ResumeDraftRenderer(
            ResumeDocumentValidator validator, ResumeRenderer resumeRenderer, Clock clock, Duration waitForRender) {
        this.validator = validator;
        this.resumeRenderer = resumeRenderer;
        this.rendersPerOwner = new FixedWindowCounter<>(RENDERS_PER_WINDOW, RENDER_WINDOW, clock);
        this.waitForRender = waitForRender;
    }

    public ResumeDraftRendering render(UUID ownerId, String json, TemplateVariant variant) {
        Optional<Duration> refusedFor = rendersPerOwner.countAttempt(ownerId);
        if (refusedFor.isPresent()) {
            return new ResumeDraftRendering.RateLimited(refusedFor.get());
        }
        int bytes = json.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > ResumeService.MAX_DOCUMENT_BYTES) {
            return new ResumeDraftRendering.TooLarge(bytes, ResumeService.MAX_DOCUMENT_BYTES);
        }
        try {
            if (!renderTurns.tryAcquire(waitForRender.toMillis(), TimeUnit.MILLISECONDS)) {
                return new ResumeDraftRendering.Busy(RETRY_WHEN_BUSY);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new ResumeDraftRendering.Busy(RETRY_WHEN_BUSY);
        }
        try {
            return switch (validator.checkDraft(json)) {
                case ResumeDraftCheck.Invalid invalid -> new ResumeDraftRendering.Invalid(invalid.problems());
                case ResumeDraftCheck.Renderable renderable ->
                    new ResumeDraftRendering.Rendered(
                            resumeRenderer.render(renderable.content(), variant).html());
            };
        } finally {
            renderTurns.release();
        }
    }
}
