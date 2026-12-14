package io.github.dshelemonchak.markupresume.pdf;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A CV as a PDF download, as the Node app's GET /api/v1/resumes/:slug/pdf answers it. */
@RestController
class PdfController {

    private final PdfExportService pdfExportService;

    PdfController(PdfExportService pdfExportService) {
        this.pdfExportService = pdfExportService;
    }

    /**
     * The visual version, or the ATS one with {@code ?mode=ats}. A PDF the check finds problems in is held back
     * unless {@code ?force=1}: the UI shows the problems and lets the user download it anyway.
     */
    @GetMapping("/api/v1/resumes/{slug}/pdf")
    ResponseEntity<Object> pdf(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable String slug,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String force)
            throws IOException, InterruptedException {
        TemplateVariant variant = "ats".equals(mode) ? TemplateVariant.ATS : TemplateVariant.VISUAL;
        return switch (pdfExportService.export(user.id(), slug, variant)) {
            case PdfExportResult.Unavailable ignored ->
                JsonErrors.response(HttpStatus.NOT_IMPLEMENTED.value(), new FailureResponse("pdf-unavailable"));
            case PdfExportResult.InvalidSlug ignored ->
                JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new FailureResponse("invalid-slug"));
            case PdfExportResult.NotFound ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found"));
            case PdfExportResult.NoVariant noVariant ->
                JsonErrors.response(
                        HttpStatus.UNPROCESSABLE_CONTENT.value(),
                        new NoVariantResponse("no-variant", noVariant.problem()));
            case PdfExportResult.RateLimited limited ->
                JsonErrors.response(
                        HttpStatus.TOO_MANY_REQUESTS.value(),
                        new FailureResponse("pdf-rate-limited"),
                        retryAfter(limited.retryAfter()));
            case PdfExportResult.Busy busy ->
                JsonErrors.response(
                        HttpStatus.SERVICE_UNAVAILABLE.value(),
                        new FailureResponse("pdf-busy"),
                        retryAfter(busy.retryAfter()));
            case PdfExportResult.Exported exported
            when !exported.problems().isEmpty() && !"1".equals(force) ->
                JsonErrors.response(
                        HttpStatus.UNPROCESSABLE_CONTENT.value(),
                        new CheckFailedResponse("pdf-check-failed", exported.problems()));
            case PdfExportResult.Exported exported ->
                ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION, attachment(exported.fileName()))
                        .cacheControl(CacheControl.noStore())
                        .body(exported.pdf());
        };
    }

    private static HttpHeaders retryAfter(Duration wait) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(wait.toSeconds()));
        return headers;
    }

    /**
     * Content-Disposition for a download: an ASCII fallback name, and the real one for browsers that read it. The
     * fallback replaces each UTF-16 unit outside printable ASCII, as the Node app's regular expression does.
     */
    static String attachment(String fileName) {
        StringBuilder ascii = new StringBuilder();
        for (char c : fileName.toCharArray()) {
            ascii.append(c < 0x20 || c > 0x7e || c == '"' || c == '\\' ? '_' : c);
        }
        return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encodeUriComponent(fileName);
    }

    /** JavaScript's encodeURIComponent: URLEncoder writes spaces as "+" and escapes ! ' ( ) ~, which it leaves. */
    private static String encodeUriComponent(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("%21", "!")
                .replace("%27", "'")
                .replace("%28", "(")
                .replace("%29", ")")
                .replace("%7E", "~");
    }

    record FailureResponse(String error) {}

    /** 422: the CV's template has no ATS version, or no styles at all. */
    record NoVariantResponse(String error, String problem) {}

    /** 422: what the PDF check found, as codes the UI phrases. */
    record CheckFailedResponse(String error, List<PdfProblem> problems) {}
}
