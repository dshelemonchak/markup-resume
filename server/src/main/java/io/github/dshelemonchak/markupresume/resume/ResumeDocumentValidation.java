package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.TemplateRef;
import java.util.List;

/** What the checks of an incoming CV document end in (ADR-0024). */
public sealed interface ResumeDocumentValidation {

    /**
     * The document as it will be stored: canonical, with the template styles in, and the template it names. Only
     * {@link ResumeDocumentValidator} builds one, so nothing unchecked reaches storage.
     */
    record Valid(String html, TemplateRef template) implements ResumeDocumentValidation {}

    /** Everything wrong with the document, phrased for whoever sent it. */
    record Invalid(List<String> problems) implements ResumeDocumentValidation {}
}
