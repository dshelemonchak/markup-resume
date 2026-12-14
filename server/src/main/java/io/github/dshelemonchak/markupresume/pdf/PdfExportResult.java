package io.github.dshelemonchak.markupresume.pdf;

import java.time.Duration;
import java.util.List;

/** What exporting a CV to PDF came to. */
public sealed interface PdfExportResult {

    /** No Chromium to print with (CHROME_PATH unset). */
    record Unavailable() implements PdfExportResult {}

    /** The address is not a slug; a revision ("slug@7") is not exported either. */
    record InvalidSlug() implements PdfExportResult {}

    record NotFound() implements PdfExportResult {}

    /** The ATS version was asked for, and the CV's template has none. */
    record NoVariant(String problem) implements PdfExportResult {}

    /**
     * The PDF, the file name for the download, from the document's {@code <title>}, and what the PDF check found:
     * empty when the PDF reads like the page.
     */
    record Exported(byte[] pdf, String fileName, List<PdfProblem> problems) implements PdfExportResult {}

    /** The user has used up their exports for now. */
    record RateLimited(Duration retryAfter) implements PdfExportResult {}

    /** Another export is rendering and did not finish in time. */
    record Busy(Duration retryAfter) implements PdfExportResult {}
}
