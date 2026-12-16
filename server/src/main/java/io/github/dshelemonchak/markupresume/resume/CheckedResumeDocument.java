package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.template.TemplateRef;

/** An incoming CV after the checks that need no database: ready to store, or rejected. */
public sealed interface CheckedResumeDocument permits CheckedResumeDocument.Ready, ResumeRejection {

    /** The content as it will be stored, parsed and as canonical JSON, and the template it resolved to. */
    record Ready(ResumeContent content, String json, TemplateRef template) implements CheckedResumeDocument {}
}
