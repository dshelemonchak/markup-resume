package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.TemplateRef;

/** An incoming document after the checks that need no database: ready to store, or rejected. */
public sealed interface CheckedResumeDocument permits CheckedResumeDocument.Ready, ResumeRejection {

    /** The document as it will be stored, canonical and with the template styles in, and the CV's new title. */
    record Ready(String html, TemplateRef template, String title) implements CheckedResumeDocument {}
}
