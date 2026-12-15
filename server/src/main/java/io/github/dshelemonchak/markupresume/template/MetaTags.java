package io.github.dshelemonchak.markupresume.template;

import java.util.Optional;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/** The meta tags a CV document carries in the resume: namespace, such as resume:template (ADR-0017). */
public final class MetaTags {

    private MetaTags() {}

    /**
     * The content of the first {@code <meta name="…" content="…">} in {@code <head>} with this name, as a browser
     * parses the document. None when the tag is absent or its content is empty.
     */
    public static Optional<String> read(String html, String name) {
        return read(Jsoup.parse(html), name);
    }

    public static Optional<String> read(Document document, String name) {
        return document.head().children().stream()
                .filter(element -> element.normalName().equals("meta")
                        && element.attr("name").equals(name))
                .findFirst()
                .map(meta -> meta.attr("content").trim())
                .filter(content -> !content.isEmpty());
    }
}
