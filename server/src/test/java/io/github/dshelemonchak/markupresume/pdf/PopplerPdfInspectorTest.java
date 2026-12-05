package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The cases of inspect-pdf.test.ts in packages/app, on output poppler printed. */
class PopplerPdfInspectorTest {

    @Test
    void readsPdffontsOutputWithTypesThatContainSpaces() {
        String output = String.join(
                "\n",
                "name                                 type              encoding         emb sub uni object ID",
                "------------------------------------ ----------------- ---------------- --- --- --- ---------",
                "AAAAAA+Inter-Bold                    CID TrueType      Identity-H       yes yes yes      4  0",
                "[none]                               Type 3            Custom           yes no  no       9  0",
                "");

        assertThat(PopplerPdfInspector.parseFonts(output))
                .containsExactly(
                        new PdfFacts.Font("AAAAAA+Inter-Bold", "CID TrueType", true, true),
                        new PdfFacts.Font("[none]", "Type 3", true, false));
    }

    @Test
    void readsLinkTargetsFromPdftohtmlXmlDecodingEntities() {
        String xml = "<text top=\"1\" left=\"1\" width=\"1\" height=\"1\" font=\"3\">"
                + "<a href=\"mailto:a@example.com\">a@example.com</a></text>\n"
                + "<text top=\"2\" left=\"1\" width=\"1\" height=\"1\" font=\"3\">"
                + "<a href=\"https://x.com/?a=1&amp;b=2\">x</a></text>";

        assertThat(PopplerPdfInspector.parseLinks(xml))
                .containsExactly("mailto:a@example.com", "https://x.com/?a=1&b=2");
    }
}
