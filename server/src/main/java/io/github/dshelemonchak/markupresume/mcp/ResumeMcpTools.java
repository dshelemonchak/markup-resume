package io.github.dshelemonchak.markupresume.mcp;

import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.ResumeSummary;
import io.github.dshelemonchak.markupresume.template.TemplateGuide;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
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
