package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The cases of pdf-check.test.ts in packages/app. */
class PdfCheckTest {

    private static final PdfFacts.Font FONT = new PdfFacts.Font("Inter-Regular", "CID TrueType", true, true);

    private static final String TEXT =
            "Alex Morgan\nContacts\nalex@example.com\nExperience\nBuilt end-to-end features.";

    private static final PageSnapshot PAGE = new PageSnapshot(
            "CV",
            List.of("Alex Morgan", "Contacts", "alex@example.com", "Experience", "Built end-to-end features."),
            List.of(new PageSnapshot.Link("mailto:alex@example.com", "alex@example.com")));

    private static PdfFacts pdf(String text) {
        return new PdfFacts(List.of(FONT), text, List.of("mailto:alex@example.com"));
    }

    @Test
    void passesAPdfWhoseTextReadsLikeThePageLineBreaksAndABrokenHyphenatedWordIncluded() {
        String text = "Alex Morgan\nContacts\nalex@example.com\nExperience\nBuilt end-\nto-end features.\n";

        assertThat(PdfCheck.check(PAGE, pdf(text))).isEmpty();
    }

    @Test
    void treatsDashesQuotesAndSpacesThePdfWritesDifferentlyAsTheSameText() {
        PageSnapshot typographic = new PageSnapshot("CV", List.of("2020 – 2022", "Alex’s CV"), List.of());

        assertThat(PdfCheck.check(typographic, new PdfFacts(List.of(FONT), "2020 - 2022\nAlex's CV", List.of())))
                .isEmpty();
    }

    @Test
    void findsWordsSplitByLetterSpacing() {
        String text = "A l e x Morgan\nContacts\nalex@example.com\nExperience\nBuilt end-to-end features.";

        assertThat(PdfCheck.check(PAGE, pdf(text)))
                .containsExactly(
                        new PdfProblem.WordsMissing(List.of("Alex")),
                        new PdfProblem.WordsExtra(List.of("A", "l", "e", "x")));
    }

    @Test
    void findsColumnsReadAcrossBlocksOutOfOrderAndBlocksCutInto() {
        String across = "Alex Morgan\nExperience\nContacts\nalex@example.com\nBuilt end-to-end features.";
        assertThat(PdfCheck.check(PAGE, pdf(across))).containsExactly(new PdfProblem.BlockOutOfOrder("Experience"));

        String cut = "Alex Morgan\nContacts\nalex@example.com\nExperience\nBuilt end-to-end\nContacts\nfeatures.";
        assertThat(PdfCheck.check(PAGE, pdf(cut))).contains(new PdfProblem.BlockSplit("Built end-to-end features."));
    }

    @Test
    void findsFontsThatGiveNoTextBack() {
        List<PdfFacts.Font> fonts = List.of(
                new PdfFacts.Font("Shapes", "Type 3", true, true),
                new PdfFacts.Font("Loose", "CID TrueType", false, true),
                new PdfFacts.Font("NoMap", "CID TrueType", true, false));

        assertThat(PdfCheck.check(PAGE, new PdfFacts(fonts, TEXT, List.of("mailto:alex@example.com"))))
                .containsExactly(
                        new PdfProblem.FontType3("Shapes"),
                        new PdfProblem.FontNotEmbedded("Loose"),
                        new PdfProblem.FontNoUnicode("NoMap"));
    }

    @Test
    void findsLinksThatDoNotClick() {
        assertThat(PdfCheck.check(PAGE, new PdfFacts(List.of(FONT), TEXT, List.of())))
                .containsExactly(new PdfProblem.LinkNotClickable("alex@example.com", "mailto:alex@example.com"));
    }
}
