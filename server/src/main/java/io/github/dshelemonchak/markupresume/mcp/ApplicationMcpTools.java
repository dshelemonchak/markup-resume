package io.github.dshelemonchak.markupresume.mcp;

import io.github.dshelemonchak.markupresume.application.ApplicationDraft;
import io.github.dshelemonchak.markupresume.application.ApplicationImportResult;
import io.github.dshelemonchak.markupresume.application.ApplicationService;
import io.github.dshelemonchak.markupresume.application.ApplicationView;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ApplicationMcpTools {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ApplicationService applicationService;

    ApplicationMcpTools(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @McpTool(
            name = "list_applications",
            title = "List applications",
            description = "Lists the user's job applications in Markup Résumé, newest application date first. Each"
                    + " entry has its id (use it as resolution.id in import_applications), company, position,"
                    + " vacancyUrl, status (saved, applied, interview, offer, rejected, noReply), sentRevision (the CV"
                    + " revision that was sent, as slug@number, when known), appliedAt, updatedAt, stack, salaryText,"
                    + " employmentNote, nextStep, comment and hasLetter. appliedAt and updatedAt come back as ISO"
                    + " timestamps (e.g. 2026-12-01T00:00:00.000Z) while import_applications takes yyyy-MM-dd: use the"
                    + " date part. Applications are independent of any CV.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public ApplicationList listApplications() {
        return new ApplicationList(applicationService.list(caller().id()).stream()
                .map(ApplicationView::of)
                .toList());
    }

    @McpTool(
            name = "import_applications",
            title = "Import applications",
            description = "Adds job applications to Markup Résumé, up to " + ApplicationService.MAX_ROWS_PER_IMPORT
                    + " rows per call and " + ApplicationService.MAX_APPLICATIONS_PER_USER + " per user. Only company"
                    + " is required. status must be exactly one of saved, applied, interview, offer, rejected, noReply"
                    + " (default saved); anything else rejects the call. appliedAt is yyyy-MM-dd, or MM-dd for the"
                    + " current year; a future date is rejected. sentRevision is slug@number of an existing CV"
                    + " revision. A row counts as already stored when company, position and the day of appliedAt match"
                    + " a stored application (case and surrounding spaces ignored). Per row the answer is one of:"
                    + " created (written); unchanged (already stored with the same fields, nothing written); conflict"
                    + " (stored with different fields: both versions and the stored id are returned, nothing written);"
                    + " ambiguous (position or appliedAt is missing, the company is already stored and the fields the"
                    + " row does give differ from every stored row of that company: those rows are returned, nothing"
                    + " written); updated (a resolution update was applied); skipped (a"
                    + " resolution skip dropped the row). A row without position or appliedAt is unchanged when every"
                    + " field it does give equals a stored row of that company (a row with only company matches any"
                    + " stored row of that company). Ask"
                    + " the user what to do with each conflict or ambiguous row, then call again with only those rows,"
                    + " each with a resolution whose action must be exactly one of update, skip, createAnyway (anything"
                    + " else rejects the call): {action: update, id: <stored id>} changes only the fields given in the"
                    + " row and keeps the others (an omitted status stays as stored); {action: skip} drops the row;"
                    + " {action: createAnyway} adds it as a new application (without status it is created as saved)."
                    + " All-or-nothing validation: if any row is invalid, nothing is written and every problem is"
                    + " listed in one answer, including a sentRevision that does not exist. Rows are matched in order,"
                    + " so a later row sees what an earlier row of the same call wrote. The whole call is one"
                    + " transaction.",
            annotations =
                    @McpTool.McpAnnotations(destructiveHint = false, idempotentHint = false, openWorldHint = false))
    public CallToolResult importApplications(
            @McpToolParam(description = "The rows to import, in the order of the source.")
                    List<ApplicationDraft> applications) {
        return switch (applicationService.importApplications(caller().id(), applications)) {
            case ApplicationImportResult.Processed processed -> text(JSON.writeValueAsString(processed));
            case ApplicationImportResult.Rejected rejected -> {
                StringBuilder message = new StringBuilder("Nothing was imported:");
                rejected.problems().forEach(problem -> message.append("\n- ").append(problem));
                yield CallToolResult.builder()
                        .addTextContent(message.toString())
                        .isError(true)
                        .build();
            }
        };
    }

    private static CallToolResult text(String message) {
        return CallToolResult.builder().addTextContent(message).build();
    }

    private static CurrentUser caller() {
        return (CurrentUser)
                SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public record ApplicationList(List<ApplicationView> applications) {}
}
