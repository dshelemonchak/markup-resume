package io.github.dshelemonchak.markupresume.resume;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.github.dshelemonchak.markupresume.error.JsonErrors;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.time.WireTime;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The CVs of the signed-in user, as the Node app's /api/v1/resumes routes answer them, and each template's example. */
@RestController
class ResumeController {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final ResumeService resumeService;
    private final ResumeDraftRenderer resumeDraftRenderer;
    private final ResumeRenderer resumeRenderer;

    ResumeController(
            ResumeService resumeService, ResumeDraftRenderer resumeDraftRenderer, ResumeRenderer resumeRenderer) {
        this.resumeService = resumeService;
        this.resumeDraftRenderer = resumeDraftRenderer;
        this.resumeRenderer = resumeRenderer;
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

    @GetMapping("/api/v1/templates/{name}/document")
    ResponseEntity<Object> templateExample(@PathVariable String name) {
        return resumeRenderer
                .renderExample(name)
                .map(example -> page(example.html()))
                .orElseGet(() -> JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found")));
    }

    @GetMapping("/api/v1/resumes/{slug}/content")
    ResponseEntity<Object> content(@AuthenticationPrincipal CurrentUser user, @PathVariable String slug) {
        return switch (resumeService.readContent(user.id(), slug)) {
            case ResumeContentResult.InvalidSlug ignored ->
                JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new FailureResponse("invalid-slug"));
            case ResumeContentResult.NotFound ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found"));
            case ResumeContentResult.Found found -> ResponseEntity.ok(ContentResponse.of(found));
        };
    }

    @PostMapping(path = "/api/v1/resumes/{slug}/revisions", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Object> saveRevision(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable String slug,
            @RequestParam int basedOn,
            @RequestParam int seen,
            @RequestBody String content) {
        return switch (resumeService.saveEdit(user.id(), slug, basedOn, seen, content)) {
            case ResumeSaveResult.Saved saved -> ResponseEntity.ok(new SavedResponse(saved.number(), true));
            case ResumeSaveResult.Unchanged unchanged ->
                ResponseEntity.ok(new SavedResponse(unchanged.number(), false));
            case ResumeRejection.InvalidSlug ignored ->
                JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new FailureResponse("invalid-slug"));
            case ResumeSaveResult.NotFound ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("not-found"));
            case ResumeSaveResult.UnknownRevision ignored ->
                JsonErrors.response(HttpStatus.NOT_FOUND.value(), new FailureResponse("unknown-revision"));
            case ResumeEditResult.Conflict conflict ->
                JsonErrors.response(
                        HttpStatus.CONFLICT.value(),
                        new ConflictResponse("revision-conflict", conflict.current(), wireName(conflict.author())));
            case ResumeRejection.TooLarge tooLarge ->
                JsonErrors.response(
                        HttpStatus.CONTENT_TOO_LARGE.value(),
                        new TooLargeResponse("too-large", tooLarge.bytes(), tooLarge.limitBytes()));
            case ResumeRejection.InvalidDocument invalid ->
                JsonErrors.response(
                        HttpStatus.UNPROCESSABLE_CONTENT.value(),
                        new InvalidContentResponse("invalid-content", invalid.problems()));
            case ResumeLimitReached.TooManyRevisions tooMany ->
                JsonErrors.response(
                        HttpStatus.CONFLICT.value(),
                        new TooManyRevisionsResponse("too-many-revisions", tooMany.limit()));
            case ResumeLimitReached.StorageFull full ->
                JsonErrors.response(
                        HttpStatus.CONFLICT.value(),
                        new StorageFullResponse("storage-full", full.usedBytes(), full.limitBytes()));
            case ResumeLimitReached.RateLimited limited ->
                retryLater(HttpStatus.TOO_MANY_REQUESTS, "rate-limited", limited.retryAfter());
            case ResumeLimitReached.Busy busy -> retryLater(HttpStatus.SERVICE_UNAVAILABLE, "busy", busy.retryAfter());
            case ResumeLimitReached.TooManyResumes ignored ->
                throw new IllegalStateException("Saving a revision creates no CV");
        };
    }

    @PostMapping(path = "/api/v1/resumes/render", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Object> renderDraft(
            @AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) String mode,
            @RequestBody String content) {
        return switch (resumeDraftRenderer.render(user.id(), content, variantOf(mode))) {
            case ResumeDraftRendering.Rendered rendered -> page(rendered.html());
            case ResumeDraftRendering.Invalid invalid ->
                JsonErrors.response(
                        HttpStatus.UNPROCESSABLE_CONTENT.value(),
                        new InvalidContentResponse("invalid-content", invalid.problems()));
            case ResumeDraftRendering.TooLarge tooLarge ->
                JsonErrors.response(
                        HttpStatus.CONTENT_TOO_LARGE.value(),
                        new TooLargeResponse("too-large", tooLarge.bytes(), tooLarge.limitBytes()));
            case ResumeDraftRendering.RateLimited limited ->
                retryLater(HttpStatus.TOO_MANY_REQUESTS, "rate-limited", limited.retryAfter());
            case ResumeDraftRendering.Busy busy ->
                retryLater(HttpStatus.SERVICE_UNAVAILABLE, "busy", busy.retryAfter());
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

    private static ResponseEntity<Object> retryLater(HttpStatus status, String error, Duration wait) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, (wait.toMillis() + 999) / 1000)));
        return JsonErrors.response(status.value(), new FailureResponse(error), headers);
    }

    private static String wireName(RevisionAuthor author) {
        return author.name().toLowerCase(Locale.ROOT);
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
                    WireTime.ISO_MILLIS.format(resume.updatedAt()),
                    resume.pinned(),
                    resume.tags());
        }
    }

    record ContentResponse(
            int revision, String author, @JsonRawValue String content) {

        static ContentResponse of(ResumeContentResult.Found found) {
            return new ContentResponse(found.number(), wireName(found.author()), found.json());
        }
    }

    record SavedResponse(int revision, boolean saved) {}

    record ConflictResponse(String error, int revision, String author) {}

    record TooLargeResponse(String error, int bytes, int limitBytes) {}

    record InvalidContentResponse(String error, List<ResumeProblem> problems) {}

    record TooManyRevisionsResponse(String error, int limit) {}

    record StorageFullResponse(String error, long usedBytes, long limitBytes) {}

    record PinnedResponse(boolean pinned) {}

    /** An error of this route, in the Node app's shape: the short code of what went wrong, and nothing else. */
    record FailureResponse(String error) {}

    /** 422: the CV's template has no version for the mode asked for, or no styles at all. */
    record NoVariantResponse(String error, String problem) {}
}
