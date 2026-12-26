package io.github.dshelemonchak.markupresume.mcp;

import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import io.github.dshelemonchak.markupresume.resume.ResumeContentResult;
import io.github.dshelemonchak.markupresume.resume.ResumeCreateResult;
import io.github.dshelemonchak.markupresume.resume.ResumeLimitReached;
import io.github.dshelemonchak.markupresume.resume.ResumeRejection;
import io.github.dshelemonchak.markupresume.resume.ResumeSaveResult;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.ResumeSummary;
import io.github.dshelemonchak.markupresume.resume.ResumeTagsResult;
import io.github.dshelemonchak.markupresume.resume.RevisionAuthor;
import io.github.dshelemonchak.markupresume.resume.Tag;
import io.github.dshelemonchak.markupresume.resume.TagAssignment;
import io.github.dshelemonchak.markupresume.template.TemplateGuide;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.time.WireTime;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.UserService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The MCP tools for Claude (ADR-0003), with the names, descriptions and answers of the Node app's mcp-server.ts. A
 * tool runs on the request's thread, so the caller is the one the /mcp security chain authenticated.
 */
@Component
public class ResumeMcpTools {

    private static final int KIB = 1024;

    private static final String RESUME_ADDRESS = "The resume's slug from list_resumes, for its current revision"
            + " (\"frontend-engineer\"), or slug@number for another revision (\"frontend-engineer@7\"). Format"
            + " examples only, not existing CVs.";

    static final String SET_RESUME_TAGS_DESCRIPTION =
            "Replaces the tags of each listed CV; an empty list clears a CV's tags. Allowed tags: angular, react,"
                    + " frontend, fullstack, java. All-or-nothing: if any entry is refused, no CV is changed. This is"
                    + " the way to retag all CVs in one call: call list_resumes and read_resume first, then send every"
                    + " CV with its full tag list. Each slug may appear once; the CV's content is not touched.";

    private final ResumeService resumeService;
    private final TemplateLibrary templateLibrary;
    private final UserService userService;

    ResumeMcpTools(ResumeService resumeService, TemplateLibrary templateLibrary, UserService userService) {
        this.resumeService = resumeService;
        this.templateLibrary = templateLibrary;
        this.userService = userService;
    }

    @McpTool(
            name = "list_resumes",
            title = "List CVs",
            description = "Lists the CVs stored in Markup Résumé, most recently changed first. Each entry has the CV"
                    + " slug (use it with read_resume and write_resume), its display title and the time of the last"
                    + " change. Call this first when the user refers to a CV by name rather than by slug.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public ResumeList listResumes() {
        return new ResumeList(resumeService.list(caller().id()).stream()
                .map(ResumeListItem::of)
                .toList());
    }

    @McpTool(
            name = "read_resume",
            title = "Read CV",
            description = "Returns the JSON content of one revision of a CV, the current one unless the address names"
                    + " another. The first part says which revision it is; the second part is the content: the CV's"
                    + " title, its template and all its text, in the shape read_template describes. Markup Résumé"
                    + " renders the page from it with the template; there is no HTML or CSS to edit. Always read the CV"
                    + " right before editing it, and base the edit on exactly this content. To get a PDF, the user must"
                    + " select the CV in the Markup Résumé application UI and click \"Export PDF\".",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public CallToolResult readResume(@McpToolParam(description = RESUME_ADDRESS) String resume) {
        return switch (resumeService.readContent(caller().id(), resume)) {
            case ResumeContentResult.Found found ->
                CallToolResult.builder()
                        .addTextContent(revisionNote(
                                ResumeAddress.parse(resume).orElseThrow().slug(), found))
                        .addTextContent(found.json())
                        .addTextContent(tagsNote(
                                ResumeAddress.parse(resume).orElseThrow().slug()))
                        .build();
            case ResumeContentResult.InvalidSlug ignored -> invalidSlug(resume);
            case ResumeContentResult.NotFound ignored -> notFound(resume);
        };
    }

    @McpTool(
            name = "write_resume",
            title = "Write CV",
            description = "Replaces the whole JSON content of an existing CV; for a new CV use create_resume. There is"
                    + " no partial update: send the complete content, with every part you did not mean to change kept"
                    + " exactly as read_resume returned it. The content is one JSON object in the shape read_template"
                    + " describes, with a non-empty title; the size limit is "
                    + ResumeService.MAX_DOCUMENT_BYTES / KIB
                    + " KiB. Every write becomes a new numbered revision and the previous ones stay, so the user can go"
                    + " back; the user sees the change live in the Markup Résumé viewer. Written by slug alone, it"
                    + " builds on the current revision and sending the same content again changes nothing. Written to"
                    + " slug@number, it builds on that revision, as when the user asks to start again from it. Rejected"
                    + " content is not saved; the error lists what to fix. This tool only saves the CV; it does not"
                    + " export PDF. After saving, direct the user to select the CV in the Markup Résumé application UI"
                    + " and click \"Export PDF\" if they need a PDF.",
            annotations =
                    @McpTool.McpAnnotations(destructiveHint = true, idempotentHint = false, openWorldHint = false))
    public CallToolResult writeResume(
            @McpToolParam(description = RESUME_ADDRESS + " Only existing CVs can be written.") String resume,
            @McpToolParam(description = "The complete new JSON content.") String content) {
        return switch (resumeService.saveDocument(caller().id(), resume, content, RevisionAuthor.CLAUDE)) {
            case ResumeSaveResult.Saved saved -> text(savedNote(saved));
            case ResumeSaveResult.Unchanged ignored ->
                text("CV \"" + resume + "\" already has exactly this content; nothing was written.");
            case ResumeRejection.InvalidSlug ignored -> invalidSlug(resume);
            case ResumeSaveResult.NotFound ignored -> notFound(resume);
            case ResumeSaveResult.UnknownRevision ignored ->
                failure("CV \"" + resume + "\" has no such revision. Read it by its slug to see the current revision.");
            case ResumeRejection.TooLarge tooLarge -> tooLarge(tooLarge);
            case ResumeRejection.InvalidDocument invalid -> notSaved(invalid);
            case ResumeLimitReached limitReached -> limitReached(resume, limitReached);
        };
    }

    @McpTool(
            name = "create_resume",
            title = "Create CV",
            description = "Creates a new CV from complete JSON content, under a new slug. Use it when the user asks"
                    + " for a new CV, for example one tailored to a vacancy; to change an existing CV use write_resume"
                    + " instead. Never replaces an existing CV: if the slug is taken, nothing is written and you can"
                    + " pick another. Build the content by the rules and example from read_template; the same checks as"
                    + " in write_resume apply. Give it its own title so the user can tell it apart in the Markup Résumé"
                    + " viewer. This tool only creates the CV; it does not export PDF. To get a PDF, the user must"
                    + " select the CV in the Markup Résumé application UI and click \"Export PDF\".",
            annotations =
                    @McpTool.McpAnnotations(destructiveHint = false, idempotentHint = false, openWorldHint = false))
    public CallToolResult createResume(
            @McpToolParam(
                            description = "A new slug: lower-case words joined by single hyphens, describing the CV,"
                                    + " e.g. \"frontend-acme\". Must not be in list_resumes.")
                    String resume,
            @McpToolParam(description = "The complete JSON content of the new CV.") String content) {
        return switch (resumeService.createDocument(caller().id(), resume, content, RevisionAuthor.CLAUDE)) {
            case ResumeCreateResult.Created ignored ->
                text("Created CV \"" + resume + "\". The user sees it in the Markup Résumé viewer.");
            case ResumeCreateResult.AlreadyExists ignored ->
                failure("A CV \"" + resume + "\" already exists; nothing was written. Choose a slug that is not in"
                        + " list_resumes, or use write_resume if you meant to change that CV.");
            case ResumeRejection.InvalidSlug ignored ->
                failure("\"" + resume + "\" is not a valid slug: use lower-case words joined by single hyphens.");
            case ResumeRejection.TooLarge tooLarge -> tooLarge(tooLarge);
            case ResumeRejection.InvalidDocument invalid -> notSaved(invalid);
            case ResumeLimitReached limitReached -> limitReached(resume, limitReached);
        };
    }

    @McpTool(
            name = "set_resume_tags",
            title = "Set CV tags",
            description = SET_RESUME_TAGS_DESCRIPTION,
            annotations =
                    @McpTool.McpAnnotations(destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public CallToolResult setResumeTags(
            @McpToolParam(description = "One entry per CV: its slug and the complete list of its tags.")
                    List<ResumeTags> resumes) {
        List<TagAssignment> assignments = resumes.stream()
                .map(entry -> new TagAssignment(entry.slug(), entry.tags()))
                .toList();
        return switch (resumeService.replaceTags(caller().id(), assignments)) {
            case ResumeTagsResult.Replaced replaced ->
                text("Tags set: "
                        + replaced.resumes().stream()
                                .map(resume -> resume.slug() + " = " + tagList(resume.tags()))
                                .collect(Collectors.joining("; "))
                        + ".");
            case ResumeTagsResult.Empty ignored -> failure("No CVs were given; nothing was changed.");
            case ResumeTagsResult.DuplicateSlug duplicate ->
                failure("CV \"" + duplicate.slug() + "\" is listed twice; nothing was changed.");
            case ResumeTagsResult.InvalidSlug invalid ->
                failure("\"" + invalid.slug() + "\" is not a valid slug: lower-case words joined by single hyphens."
                        + " Nothing was changed.");
            case ResumeTagsResult.NotFound missing ->
                failure("There is no CV \"" + missing.slug() + "\". Use a slug from list_resumes. Nothing was"
                        + " changed.");
            case ResumeTagsResult.UnknownTag unknown ->
                failure("\"" + unknown.tag() + "\" is not a tag. Allowed: "
                        + Stream.of(Tag.values()).map(Tag::label).collect(Collectors.joining(", "))
                        + ". Nothing was changed.");
        };
    }

    @McpTool(
            name = "read_template",
            title = "Read template",
            description = "Returns a CV template's rules: the JSON content shape,"
                    + " the rules for the text, the page limits (page size, block heights, and what to cut when the CV"
                    + " is too long) and a complete example of the content. Call it before create_resume or"
                    + " write_resume, for the template the CV names in its template field.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public CallToolResult readTemplate(
            @McpToolParam(
                            description = "The template the CV names in its template field. For a new CV: the one the"
                                    + " user named, or else the template of the CV it is based on. Leave it out when"
                                    + " there is neither: you get the rules of the user's default template.",
                            required = false)
                    String template) {
        if (template == null || template.isBlank()) {
            template = userService.defaultTemplate(caller().id());
        }
        Optional<TemplateGuide> guide = templateLibrary.guide(template);
        if (guide.isEmpty()) {
            return failure("There is no template \"" + template + "\". Templates: "
                    + String.join(", ", templateLibrary.names()) + ".");
        }
        String example =
                "## Example content\n\n```json\n" + guide.get().example().stripTrailing() + "\n```";
        return CallToolResult.builder()
                .addTextContent(guide.get().rules().stripTrailing() + "\n\n" + example + "\n")
                .build();
    }

    /**
     * Which revision read_resume returned, kept apart from the content so it never ends up in a later write.
     */
    private static String revisionNote(String slug, ResumeContentResult.Found found) {
        String address = slug + "@" + found.number();
        if (found.number() == found.current()) {
            return "This is " + address + ", the current revision.";
        }
        return "This is " + address + ", an earlier revision; the current one is " + slug + "@" + found.current() + ".";
    }

    /**
     * What write_resume tells Claude: the new address and, when an older base left revisions out, a warning to pass
     * on.
     */
    private static String savedNote(ResumeSaveResult.Saved saved) {
        String note = "Saved as " + saved.slug() + "@" + saved.number() + "; earlier revisions are kept.";
        if (saved.basedOnCurrent()) {
            return note;
        }
        int first = saved.basedOn() + 1;
        int last = saved.number() - 1;
        String leftOut = first == last ? "@" + first + " is" : "@" + first + " to @" + last + " are";
        return note + " Warning: it is based on " + saved.slug() + "@" + saved.basedOn() + ", so " + leftOut
                + " not in it. Tell the user, who decides what to do.";
    }

    private String tagsNote(String slug) {
        return "Tags: "
                + resumeService.list(caller().id()).stream()
                        .filter(resume -> resume.slug().equals(slug))
                        .findFirst()
                        .map(resume -> tagList(resume.tags()))
                        .orElse("none");
    }

    private static String tagList(List<String> tags) {
        return tags.isEmpty() ? "none" : String.join(", ", tags);
    }

    private static CallToolResult tooLarge(ResumeRejection.TooLarge tooLarge) {
        return failure("The content is " + (tooLarge.bytes() + KIB - 1) / KIB + " KiB; the limit is "
                + tooLarge.limitBytes() / KIB + " KiB. Nothing was saved.");
    }

    private static CallToolResult notSaved(ResumeRejection.InvalidDocument invalid) {
        StringBuilder message = new StringBuilder("The content was not saved:");
        invalid.problems().forEach(problem -> message.append("\n- ").append(problem.message()));
        return failure(message.toString());
    }

    private static CallToolResult limitReached(String resume, ResumeLimitReached limitReached) {
        return failure(
                switch (limitReached) {
                    case ResumeLimitReached.TooManyResumes tooMany ->
                        "You already have " + tooMany.limit() + " CVs, the maximum; nothing was created. Write to an"
                                + " existing CV with write_resume instead, or tell the user.";
                    case ResumeLimitReached.TooManyRevisions tooMany ->
                        "CV \"" + resume + "\" has reached " + tooMany.limit() + " revisions; no more can be written"
                                + " to it. Nothing was saved. Create a new CV with create_resume to continue, or tell"
                                + " the user.";
                    case ResumeLimitReached.StorageFull full ->
                        "The user's CVs and their revisions take " + (full.usedBytes() + KIB - 1) / KIB + " KiB of the "
                                + full.limitBytes() / KIB + " KiB allowed, and this content does not fit. Nothing was"
                                + " saved. Tell the user.";
                    case ResumeLimitReached.RateLimited rateLimited ->
                        "Too many writes; nothing was saved. Wait "
                                + rateLimited.retryAfter().toSeconds() + " seconds and retry.";
                    case ResumeLimitReached.Busy busy ->
                        "The server is busy validating other CVs; nothing was saved. Retry in "
                                + busy.retryAfter().toSeconds() + " seconds.";
                });
    }

    private static CallToolResult invalidSlug(String address) {
        return failure("\"" + address + "\" is not a valid slug or address: lower-case words joined by single"
                + " hyphens, optionally @number. Use a slug from list_resumes.");
    }

    private static CallToolResult notFound(String address) {
        return failure("There is no CV \"" + address + "\". Use a slug from list_resumes.");
    }

    private static CallToolResult text(String message) {
        return CallToolResult.builder().addTextContent(message).build();
    }

    /** A tool-level error: the model sees it and can correct the call, unlike a JSON-RPC error. */
    private static CallToolResult failure(String message) {
        return CallToolResult.builder().addTextContent(message).isError(true).build();
    }

    private static CurrentUser caller() {
        return (CurrentUser)
                SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public record ResumeTags(String slug, List<String> tags) {}

    public record ResumeList(List<ResumeListItem> resumes) {}

    /** One CV as list_resumes gives it; address names its current revision, e.g. "frontend-engineer@13". */
    public record ResumeListItem(
            String slug,
            String title,
            String updatedAt,
            int revision,
            String address,
            boolean pinned,
            List<String> tags) {

        static ResumeListItem of(ResumeSummary resume) {
            return new ResumeListItem(
                    resume.slug(),
                    resume.title(),
                    WireTime.ISO_MILLIS.format(resume.updatedAt()),
                    resume.revision(),
                    resume.slug() + "@" + resume.revision(),
                    resume.pinned(),
                    resume.tags());
        }
    }
}
