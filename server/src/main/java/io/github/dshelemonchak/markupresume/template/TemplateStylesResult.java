package io.github.dshelemonchak.markupresume.template;

/** What putting a template's styles into a document came to: the document, or why it could not be styled. */
public sealed interface TemplateStylesResult {

    record Styled(String html) implements TemplateStylesResult {}

    /** Said to whoever asked for the document: an unknown template, a missing ATS version, or no head. */
    record Problem(String problem) implements TemplateStylesResult {}
}
