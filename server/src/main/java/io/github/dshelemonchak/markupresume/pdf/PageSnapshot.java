package io.github.dshelemonchak.markupresume.pdf;

import java.util.List;

/**
 * What the rendered page holds, to compare the PDF with: the document's {@code <title>}, which names the PDF file,
 * the visible text of each text block (headings, paragraphs, list items) in document order, and the links.
 */
public record PageSnapshot(String title, List<String> blocks, List<Link> links) {

    public record Link(String href, String text) {}
}
