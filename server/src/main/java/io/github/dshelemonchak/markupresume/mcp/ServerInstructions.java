package io.github.dshelemonchak.markupresume.mcp;

import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.modelcontextprotocol.server.McpServer;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.stereotype.Component;

/**
 * What the MCP handshake tells Claude before it uses any tool, as the Node app's mcp-server.ts says it. Built here
 * rather than in application.yaml, so the list of templates comes from the style library itself.
 */
@Component
class ServerInstructions implements McpServerCustomizer<McpServer.StatelessSyncSpecification> {

    private final TemplateLibrary templateLibrary;

    ServerInstructions(TemplateLibrary templateLibrary) {
        this.templateLibrary = templateLibrary;
    }

    @Override
    public void customize(McpServer.StatelessSyncSpecification server) {
        server.instructions(text(String.join(", ", templateLibrary.names())));
    }

    private static String text(String templateNames) {
        return """
                Markup Résumé stores each CV as JSON content: its title, its template and all its text. The server renders the page from that content with the template and shows it to the user in the Markup Résumé viewer.
                PDF export is available ONLY in the Markup Résumé application UI: the user selects the CV and clicks "Export PDF". This MCP server has no PDF export tool and returns no PDF files or PDF download links.
                When asked for a PDF, finish any requested CV edits, then tell the user to open Markup Résumé, select the CV and click "Export PDF". Do not generate, convert, print or attach a PDF yourself, call PDF export endpoints, invent a download link, or claim that saving a CV exported a PDF.
                A CV names its template in the content's "template" field; templates: %s.
                Switching a CV to another template is a change of that field.
                A new CV based on an existing one keeps that CV's template. For any other new CV, call read_template without a name: it answers with the user's default template. A template the user names wins in both cases.
                Before you create a CV with create_resume or change one with write_resume, call read_template for its template and follow those rules exactly: they give the JSON shape and an example. Send only the fields they describe; unknown fields and section types are rejected.
                Each CV can carry tags (list_resumes and read_resume show them); set_resume_tags replaces the tags of one or several CVs in one call.
                There is no HTML or CSS to write: the layout and styles belong to the template. Text is plain, and **double asterisks** mark bold where the template rules allow it.
                A CV must fit one A4 page; read_template gives the page size and block heights. Add them up before you save. If the CV does not fit, merge skills into groups and remove the least relevant content, as the template rules say, and tell the user what you cut.
                Every change is kept as a numbered revision. Address a CV by its slug for the current revision ("my-resume"), or by slug@number for another one ("my-resume@7"). Write by slug alone to build on the current revision. Write to slug@number only when the user asks to start again from that revision: the result leaves out every newer revision, so tell the user so.
                The user also keeps job applications, independent of any CV: list_applications reads them and import_applications adds them, for example from a spreadsheet the user pastes. Statuses are saved, applied, interview, offer, rejected and noReply; map a sheet's "новое" to saved, "нет ответа" to noReply, "отказ" to rejected, and "не успел" to saved with that note in nextStep.
                Dates in a source sheet often lack the year. Rows are usually ordered, so the last row's year is the current year, and the year goes down by 1 after each step where the date jumps back (01.01 after 12.12 starts the previous year). BEFORE importing, show the user the years you inferred and the rows you are unsure about, and ask them to confirm. Send full yyyy-MM-dd dates.
                import_applications writes only rows it has not seen. For a row answered conflict or ambiguous nothing was written: ask the user per row whether to update the stored application, skip the row or create it anyway, then call import_applications again with just those rows and a resolution.\
                """.formatted(templateNames);
    }
}
