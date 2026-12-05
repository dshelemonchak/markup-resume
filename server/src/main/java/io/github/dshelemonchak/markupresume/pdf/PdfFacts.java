package io.github.dshelemonchak.markupresume.pdf;

import java.util.List;

/**
 * What a PDF reader gets out of the file: the fonts, the text in content-stream order as most PDF parsers (and ATS)
 * read it, with lines ended by "\n", and the targets of the clickable links.
 */
public record PdfFacts(List<Font> fonts, String text, List<String> links) {

    /**
     * A font of the PDF: its type is e.g. "CID TrueType" or "Type 3"; {@code unicode} means it maps back to Unicode,
     * so its text can be copied.
     */
    public record Font(String name, String type, boolean embedded, boolean unicode) {}
}
