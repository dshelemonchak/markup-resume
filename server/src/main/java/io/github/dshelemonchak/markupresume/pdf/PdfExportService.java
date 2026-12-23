package io.github.dshelemonchak.markupresume.pdf;

import io.github.dshelemonchak.markupresume.ratelimit.FixedWindowCounter;
import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import io.github.dshelemonchak.markupresume.resume.ResumeDocumentResult;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Prints a CV to PDF and checks the result against the page (ADR-0009), in the visual version or the ATS one
 * (ADR-0005), which restyles the same document. The PDF comes back either way: whether a PDF with problems is handed
 * out is the caller's decision. Not transactional: the document is read first, and no connection is held while
 * Chromium prints.
 */
@Service
public class PdfExportService {

    private static final Logger log = LoggerFactory.getLogger(PdfExportService.class);

    /** Control characters, and what file systems refuse in a name. */
    private static final Pattern UNSAFE_IN_FILE_NAMES = Pattern.compile("[\\p{Cc}\\\\/:*?\"<>|]+");

    private static final int EXPORTS_PER_WINDOW = 10;
    private static final Duration EXPORT_WINDOW = Duration.ofMinutes(10);
    private static final Duration WAIT_FOR_RENDER = Duration.ofSeconds(3);
    private static final Duration RETRY_WHEN_BUSY = Duration.ofSeconds(5);

    private final ResumeService resumeService;
    private final ChromePdfRenderer renderer;
    private final PopplerPdfInspector inspector;
    private final FixedWindowCounter<UUID> exportsPerUser;
    private final Duration waitForRender;
    private final Semaphore oneRenderAtATime = new Semaphore(1);

    @Autowired
    PdfExportService(
            ResumeService resumeService, ChromePdfRenderer renderer, PopplerPdfInspector inspector, Clock clock) {
        this(resumeService, renderer, inspector, clock, WAIT_FOR_RENDER);
    }

    PdfExportService(
            ResumeService resumeService,
            ChromePdfRenderer renderer,
            PopplerPdfInspector inspector,
            Clock clock,
            Duration waitForRender) {
        this.resumeService = resumeService;
        this.renderer = renderer;
        this.inspector = inspector;
        this.exportsPerUser = new FixedWindowCounter<>(EXPORTS_PER_WINDOW, EXPORT_WINDOW, clock);
        this.waitForRender = waitForRender;
    }

    public PdfExportResult export(UUID ownerId, String address, TemplateVariant variant)
            throws IOException, InterruptedException {
        if (!renderer.isAvailable()) {
            log.warn("PDF export asked for, but no Chromium is set (CHROME_PATH)");
            return new PdfExportResult.Unavailable();
        }
        Optional<ResumeAddress> parsed = ResumeAddress.parse(address);
        if (parsed.isEmpty()) {
            return new PdfExportResult.InvalidSlug();
        }
        Optional<Duration> refusedFor = exportsPerUser.countAttempt(ownerId);
        if (refusedFor.isPresent()) {
            return new PdfExportResult.RateLimited(refusedFor.get());
        }
        return switch (resumeService.readDocument(ownerId, address, variant)) {
            case ResumeDocumentResult.InvalidSlug ignored -> new PdfExportResult.InvalidSlug();
            case ResumeDocumentResult.NotFound ignored -> new PdfExportResult.NotFound();
            case ResumeDocumentResult.NoVariant noVariant -> new PdfExportResult.NoVariant(noVariant.problem());
            case ResumeDocumentResult.Found found ->
                exported(ownerId, address, parsed.get().slug(), variant, found.html());
        };
    }

    /** "Alex Morgan – Senior Engineer" → "Alex Morgan – Senior Engineer.pdf"; characters file systems refuse go. */
    static String pdfFileName(String title, String slug) {
        String unsafeGone = UNSAFE_IN_FILE_NAMES.matcher(title).replaceAll(" ");
        String name = PdfCheck.WHITESPACE.matcher(unsafeGone).replaceAll(" ").strip();
        return (name.isEmpty() ? slug : name) + ".pdf";
    }

    private PdfExportResult exported(UUID ownerId, String address, String slug, TemplateVariant variant, String html)
            throws IOException, InterruptedException {
        if (!oneRenderAtATime.tryAcquire(waitForRender.toMillis(), TimeUnit.MILLISECONDS)) {
            log.warn("PDF export of {} for user {} refused: another export is still running", address, ownerId);
            return new PdfExportResult.Busy(RETRY_WHEN_BUSY);
        }
        long started = System.nanoTime();
        try {
            ChromePdfRenderer.RenderedResume rendered = renderer.render(html);
            List<PdfProblem> problems = PdfCheck.check(rendered.page(), inspector.inspect(rendered.pdf()));
            log.info(
                    "Exported {} ({}) of user {} in {} ms: {} bytes, problems {}",
                    address,
                    variant,
                    ownerId,
                    millisSince(started),
                    rendered.pdf().length,
                    problems.stream()
                            .map(problem -> problem.getClass().getSimpleName())
                            .toList());
            return new PdfExportResult.Exported(
                    rendered.pdf(), pdfFileName(rendered.page().title(), slug), problems);
        } catch (IOException | InterruptedException | RuntimeException failure) {
            log.warn(
                    "Exporting {} ({}) of user {} failed after {} ms",
                    address,
                    variant,
                    ownerId,
                    millisSince(started),
                    failure);
            throw failure;
        } finally {
            oneRenderAtATime.release();
        }
    }

    private static long millisSince(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
