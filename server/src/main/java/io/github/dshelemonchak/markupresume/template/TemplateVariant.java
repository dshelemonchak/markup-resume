package io.github.dshelemonchak.markupresume.template;

/**
 * The versions of a template's look: the designed one, and one column for applicant tracking systems (ADR-0005).
 * Both style the same document; storage always holds the visual one.
 */
public enum TemplateVariant {
    VISUAL,
    ATS
}
