package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import java.util.List;

/** What the checks of an incoming CV's content end in (ADR-0024). */
public sealed interface ResumeDocumentValidation {

    /**
     * The content as it will be stored: parsed, its canonical JSON, and the latest version of the template it names.
     * Only {@link ResumeDocumentValidator} builds one, so nothing unchecked reaches storage.
     */
    record Valid(ResumeContent content, String json, TemplateRef template) implements ResumeDocumentValidation {}

    /** Everything wrong with the content, phrased for whoever sent it. */
    record Invalid(List<ResumeProblem> problems) implements ResumeDocumentValidation {}
}
