package io.github.dshelemonchak.markupresume.template;

import java.util.Optional;

/** The template a document names in {@code resume:template}: "classic@0.0.4" split at the last "@". */
public record TemplateRef(String name, String version) {

    /** The reference as a document carries it, or none when it is not in that form. */
    public static Optional<TemplateRef> parse(String ref) {
        int at = ref.lastIndexOf('@');
        if (at <= 0 || at == ref.length() - 1) {
            return Optional.empty();
        }
        return Optional.of(new TemplateRef(ref.substring(0, at), ref.substring(at + 1)));
    }
}
