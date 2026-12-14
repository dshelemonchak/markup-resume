package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The CVs of the signed-in user, as the Node app's /api/v1/resumes routes answer them. */
@RestController
class ResumeController {

    /** Dates on the wire are what JavaScript's Date.toISOString() writes, milliseconds and all. */
    private static final DateTimeFormatter ISO_MILLIS =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZoneOffset.UTC);

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final ResumeService resumeService;

    ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @GetMapping("/api/v1/resumes")
    List<ResumeResponse> resumes(@AuthenticationPrincipal CurrentUser user) {
        return resumeService.list(user.id()).stream().map(ResumeResponse::of).toList();
    }

    /**
     * The CV's document as it is stored, or restyled as ATS (ADR-0005). The slug may name a revision as well
     * ("senior-angular@7"); the document is answered as a sandboxed page, since it is also opened directly.
     */
    @GetMapping("/api/v1/resumes/{slug}/document")
    ResponseEntity<Object> document(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable String slug,
            @RequestParam(required = false) String mode) {
        return switch (resumeService.readDocument(user.id(), slug, variantOf(mode))) {
            case ResumeDocumentResult.InvalidSlug ignored ->
                JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new FailureResponse("invalid-slug"));
            case ResumeDocumentResult.NotFound ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found"));
            case ResumeDocumentResult.NoVariant noVariant ->
                JsonErrors.response(
                        HttpStatus.UNPROCESSABLE_CONTENT.value(),
                        new NoVariantResponse("no-variant", noVariant.problem()));
            case ResumeDocumentResult.Found found -> page(found.html());
        };
    }

    @PostMapping("/api/v1/resumes/{slug}/pin")
    ResponseEntity<Object> togglePin(@AuthenticationPrincipal CurrentUser user, @PathVariable String slug) {
        return switch (resumeService.togglePin(user.id(), slug)) {
            case ResumePinResult.InvalidSlug ignored ->
                JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new FailureResponse("invalid-slug"));
            case ResumePinResult.NotFound ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found"));
            case ResumePinResult.Pinned pinned -> ResponseEntity.ok(new PinnedResponse(pinned.pinned()));
        };
    }

    private static ResponseEntity<Object> page(String html) {
        return ResponseEntity.ok()
                .contentType(HTML)
                // Even when the URL is opened directly, scripts in a CV never run (ADR-0002).
                .header(
                        "Content-Security-Policy",
                        "sandbox allow-same-origin; default-src 'none'; style-src 'unsafe-inline'; font-src 'self';"
                                + " img-src 'self'; base-uri 'none'; frame-ancestors 'self'")
                .cacheControl(CacheControl.noStore())
                .body(html);
    }

    /** The version a request asks for with ?mode=: ats, or the visual one by default. */
    private static TemplateVariant variantOf(String mode) {
        return "ats".equals(mode) ? TemplateVariant.ATS : TemplateVariant.VISUAL;
    }

    /** One CV in the list, as GET /api/v1/resumes answers it. */
    record ResumeResponse(
            String slug, String title, int revision, String updatedAt, boolean pinned, List<String> tags) {

        static ResumeResponse of(ResumeSummary resume) {
            return new ResumeResponse(
                    resume.slug(),
                    resume.title(),
                    resume.revision(),
                    ISO_MILLIS.format(resume.updatedAt()),
                    resume.pinned(),
                    resume.tags());
        }
    }

    record PinnedResponse(boolean pinned) {}

    /** An error of this route, in the Node app's shape: the short code of what went wrong, and nothing else. */
    record FailureResponse(String error) {}

    /** 422: the CV's template has no version for the mode asked for, or no styles at all. */
    record NoVariantResponse(String error, String problem) {}
}
