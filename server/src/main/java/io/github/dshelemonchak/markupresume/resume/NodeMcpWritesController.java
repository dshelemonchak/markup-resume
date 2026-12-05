package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The writes of the Node app's MCP server, which still answers Claude while MCP moves here: it names the user it
 * has already authenticated, and this server does the rest (validation, revisions, the event stream). Reachable
 * only from the Docker network — Caddy routes no /internal path — and it goes away with the Node MCP server.
 */
@RestController
class NodeMcpWritesController {

    private final ResumeService resumeService;

    NodeMcpWritesController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @PostMapping("/internal/resumes")
    ResponseEntity<Object> createResume(@RequestBody NewResumeRequest request) {
        if (request.ownerId() == null || request.slug() == null || request.html() == null) {
            return JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new OutcomeResponse("invalid-request"));
        }
        return ResponseEntity.ok(
                switch (resumeService.createDocument(
                        request.ownerId(), request.slug(), request.html(), RevisionAuthor.CLAUDE)) {
                    case ResumeCreateResult.Created ignored -> new OutcomeResponse("created");
                    case ResumeCreateResult.AlreadyExists ignored -> new OutcomeResponse("already-exists");
                    case ResumeRejection rejection -> rejected(rejection);
                });
    }

    @PostMapping("/internal/resumes/{address}/document")
    ResponseEntity<Object> writeResume(@PathVariable String address, @RequestBody ResumeDocumentRequest request) {
        if (request.ownerId() == null || request.html() == null) {
            return JsonErrors.response(HttpStatus.BAD_REQUEST.value(), new OutcomeResponse("invalid-request"));
        }
        return ResponseEntity.ok(
                switch (resumeService.saveDocument(request.ownerId(), address, request.html(), RevisionAuthor.CLAUDE)) {
                    case ResumeSaveResult.Saved saved ->
                        new SavedResponse(
                                "saved", saved.slug(), saved.number(), saved.basedOn(), saved.basedOnCurrent());
                    case ResumeSaveResult.Unchanged ignored -> new OutcomeResponse("unchanged");
                    case ResumeSaveResult.NotFound ignored -> new OutcomeResponse("not-found");
                    case ResumeSaveResult.UnknownRevision ignored -> new OutcomeResponse("unknown-revision");
                    case ResumeRejection rejection -> rejected(rejection);
                });
    }

    private static Object rejected(ResumeRejection rejection) {
        return switch (rejection) {
            case ResumeRejection.InvalidSlug ignored -> new OutcomeResponse("invalid-slug");
            case ResumeRejection.TooLarge tooLarge ->
                new TooLargeResponse("too-large", tooLarge.bytes(), tooLarge.limitBytes());
            case ResumeRejection.InvalidDocument invalid ->
                new InvalidDocumentResponse("invalid-document", invalid.problems());
        };
    }

    record NewResumeRequest(UUID ownerId, String slug, String html) {}

    record ResumeDocumentRequest(UUID ownerId, String html) {}

    /** Every answer carries the outcome under the same key, which is what the caller switches on. */
    record OutcomeResponse(String result) {}

    record SavedResponse(String result, String slug, int number, int basedOn, boolean basedOnCurrent) {}

    record TooLargeResponse(String result, int bytes, int limitBytes) {}

    record InvalidDocumentResponse(String result, List<String> problems) {}
}
