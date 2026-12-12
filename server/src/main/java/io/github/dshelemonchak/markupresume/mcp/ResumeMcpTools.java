package io.github.dshelemonchak.markupresume.mcp;

import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import io.github.dshelemonchak.markupresume.resume.ResumeDocumentResult;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.ResumeSummary;
import io.github.dshelemonchak.markupresume.template.TemplateGuide;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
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

    private static final DateTimeFormatter ISO_MILLIS =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZoneOffset.UTC);

    private static final String RESUME_ADDRESS = "The resume's slug from list_resumes, for its current revision"
            + " (\"frontend-engineer\"), or slug@number for another revision (\"frontend-engineer@7\"). Format"
            + " examples only, not existing CVs.";

    private final ResumeService resumeService;
    private final TemplateLibrary templateLibrary;

    ResumeMcpTools(ResumeService resumeService, TemplateLibrary templateLibrary) {
        this.resumeService = resumeService;
        this.templateLibrary = templateLibrary;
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
            description = "Returns the full HTML document of one revision of a CV, the current one unless the address"
                    + " names another. The first part says which revision it is; the second part is the document, the"
                    + " single source of truth: content, structure and styles all live in this one file. Always read"
                    + " the CV right before editing it, and base the edit on exactly this document. This tool returns"
                    + " HTML only. To get a PDF, the user must select the CV in the Markup Résumé application UI and"
                    + " click \"Export PDF\".",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public CallToolResult readResume(@McpToolParam(description = RESUME_ADDRESS) String resume) {
        return switch (resumeService.readDocument(caller().id(), resume, TemplateVariant.VISUAL)) {
            case ResumeDocumentResult.Found found ->
                CallToolResult.builder()
                        .addTextContent(revisionNote(
                                ResumeAddress.parse(resume).orElseThrow().slug(), found))
                        .addTextContent(found.html())
                        .build();
            case ResumeDocumentResult.InvalidSlug ignored -> invalidSlug(resume);
            case ResumeDocumentResult.NotFound ignored -> notFound(resume);
            // The stored (visual) document is always there; only a restyled variant can be missing.
            case ResumeDocumentResult.NoVariant noVariant -> failure(noVariant.problem());
        };
    }

    @McpTool(
            name = "read_template",
            title = "Read template",
            description = "Returns a CV template's design system: the document structure, the only class names it"
                    + " accepts, the rules for the text, the page limits (page size, margins, block heights, and what"
                    + " to cut when the CV is too long) and a complete example document. Call it before create_resume"
                    + " or write_resume, for the template the CV names in resume:template (or the one you will use"
                    + " for a new CV).",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public CallToolResult readTemplate(
            @McpToolParam(
                            description = "The template the CV names in resume:template, or for a new CV one of the"
                                    + " templates the server instructions list.")
                    String template) {
        Optional<TemplateGuide> guide = templateLibrary.guide(template);
        if (guide.isEmpty()) {
            return failure("There is no template \"" + template + "\". Templates: "
                    + String.join(", ", templateLibrary.names()) + ".");
        }
        String example =
                "## Example document\n\n```html\n" + guide.get().example().stripTrailing() + "\n```";
        return CallToolResult.builder()
                .addTextContent(guide.get().rules().stripTrailing() + "\n\n" + example + "\n")
                .build();
    }

    /**
     * Which revision read_resume returned, kept apart from the document so it never ends up in a later write.
     */
    private static String revisionNote(String slug, ResumeDocumentResult.Found found) {
        String address = slug + "@" + found.number();
        if (found.number() == found.current()) {
            return "This is " + address + ", the current revision.";
        }
        return "This is " + address + ", an earlier revision; the current one is " + slug + "@" + found.current() + ".";
    }

    private static CallToolResult invalidSlug(String address) {
        return failure("\"" + address + "\" is not a valid slug or address: lower-case words joined by single"
                + " hyphens, optionally @number. Use a slug from list_resumes.");
    }

    private static CallToolResult notFound(String address) {
        return failure("There is no CV \"" + address + "\". Use a slug from list_resumes.");
    }

    /** A tool-level error: the model sees it and can correct the call, unlike a JSON-RPC error. */
    private static CallToolResult failure(String message) {
        return CallToolResult.builder().addTextContent(message).isError(true).build();
    }

    private static CurrentUser caller() {
        return (CurrentUser)
                SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public record ResumeList(List<ResumeListItem> resumes) {}

    /** One CV as list_resumes gives it; address names its current revision, e.g. "frontend-engineer@13". */
    public record ResumeListItem(
            String slug, String title, String updatedAt, int revision, String address, boolean pinned) {

        static ResumeListItem of(ResumeSummary resume) {
            return new ResumeListItem(
                    resume.slug(),
                    resume.title(),
                    ISO_MILLIS.format(resume.updatedAt()),
                    resume.revision(),
                    resume.slug() + "@" + resume.revision(),
                    resume.pinned());
        }
    }
}
