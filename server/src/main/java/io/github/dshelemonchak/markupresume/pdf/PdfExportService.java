package io.github.dshelemonchak.markupresume.pdf;

import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import io.github.dshelemonchak.markupresume.resume.ResumeDocumentResult;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private final ResumeService resumeService;
    private final ChromePdfRenderer renderer;
    private final PopplerPdfInspector inspector;

    PdfExportService(ResumeService resumeService, ChromePdfRenderer renderer, PopplerPdfInspector inspector) {
        this.resumeService = resumeService;
        this.renderer = renderer;
        this.inspector = inspector;
    }

    public PdfExportResult export(UUID ownerId, String slug, TemplateVariant variant)
            throws IOException, InterruptedException {
        if (!renderer.isAvailable()) {
            log.warn("PDF export asked for, but no Chromium is set (CHROME_PATH)");
            return new PdfExportResult.Unavailable();
        }
        if (!ResumeAddress.isSlug(slug)) {
            return new PdfExportResult.InvalidSlug();
        }
        return switch (resumeService.readDocument(ownerId, slug, variant)) {
            case ResumeDocumentResult.InvalidSlug ignored -> new PdfExportResult.InvalidSlug();
            case ResumeDocumentResult.NotFound ignored -> new PdfExportResult.NotFound();
            case ResumeDocumentResult.NoVariant noVariant -> new PdfExportResult.NoVariant(noVariant.problem());
            case ResumeDocumentResult.Found found -> exported(ownerId, slug, variant, found.html());
        };
    }

    /** "Alex Morgan – Senior Engineer" → "Alex Morgan – Senior Engineer.pdf"; characters file systems refuse go. */
    static String pdfFileName(String title, String slug) {
        String unsafeGone = UNSAFE_IN_FILE_NAMES.matcher(title).replaceAll(" ");
        String name = PdfCheck.WHITESPACE.matcher(unsafeGone).replaceAll(" ").strip();
        return (name.isEmpty() ? slug : name) + ".pdf";
    }

    private PdfExportResult exported(UUID ownerId, String slug, TemplateVariant variant, String html)
            throws IOException, InterruptedException {
        long started = System.nanoTime();
        try {
            ChromePdfRenderer.RenderedResume rendered = renderer.render(html);
            List<PdfProblem> problems = PdfCheck.check(rendered.page(), inspector.inspect(rendered.pdf()));
            log.info(
                    "Exported {} ({}) of user {} in {} ms: {} bytes, problems {}",
                    slug,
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
                    slug,
                    variant,
                    ownerId,
                    millisSince(started),
                    failure);
            throw failure;
        }
    }

    private static long millisSince(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
