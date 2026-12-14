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
                Markup Résumé stores CVs as standalone HTML documents and shows them to the user in the Markup Résumé viewer.
                PDF export is available ONLY in the Markup Résumé application UI: the user selects the CV and clicks "Export PDF". This MCP server has no PDF export tool and returns no PDF files or PDF download links.
                When asked for a PDF, finish any requested CV edits, then tell the user to open Markup Résumé, select the CV and click "Export PDF". Do not generate, convert, print or attach a PDF yourself, call PDF export endpoints, invent a download link, or claim that saving HTML exported a PDF.
                A CV is built on a template, named in <meta name="resume:template" content="…">; templates: %s.
                Before you create a CV with create_resume or change one with write_resume, call read_template for its template and follow those rules exactly: they list the only class names and structure the template accepts.
                Each CV can carry tags (list_resumes and read_resume show them); set_resume_tags replaces the tags of one or several CVs in one call.
                Never write CSS: Markup Résumé puts the template styles into the document itself.
                A CV must fit one A4 page; read_template gives the page size and block heights. Add them up before you save. If the CV does not fit, merge skills into groups and remove the least relevant content, as the template rules say, and tell the user what you cut. Never shrink fonts or spacing to make it fit.
                Every change is kept as a numbered revision. Address a CV by its slug for the current revision ("my-resume"), or by slug@number for another one ("my-resume@7"). Write by slug alone to build on the current revision. Write to slug@number only when the user asks to start again from that revision: the result leaves out every newer revision, so tell the user so.\
                """.formatted(templateNames);
    }
}
