package io.github.dshelemonchak.markupresume.resume;

/** What asking for a CV's document came to. */
public sealed interface ResumeDocumentResult {

    /** The document to answer with, which for the ATS version is not the one stored. */
    record Found(String html) implements ResumeDocumentResult {}

    /** The address is not a CV address at all, so nothing was looked up. */
    record InvalidSlug() implements ResumeDocumentResult {}

    /** No such CV of this owner, or no such revision of it. */
    record NotFound() implements ResumeDocumentResult {}

    /** The CV's template has no version for the variant asked for, or no styles at all. */
    record NoVariant(String problem) implements ResumeDocumentResult {}
}
