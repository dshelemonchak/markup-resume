package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The download's name and its Content-Disposition, as pdfFileName and attachment() in packages/app write them. */
class PdfFileNameTest {

    @Test
    void keepsTheTitleWithoutWhatFileSystemsRefuseAndFallsBackToTheSlug() {
        assertThat(PdfExportService.pdfFileName("Alex: CV / 2026?", "x")).isEqualTo("Alex CV 2026.pdf");
        assertThat(PdfExportService.pdfFileName("  ", "sample")).isEqualTo("sample.pdf");
    }

    @Test
    void namesTheFileInAsciiAndInUtf8() {
        assertThat(PdfController.attachment("Alex – CV.pdf"))
                .isEqualTo("attachment; filename=\"Alex _ CV.pdf\"; filename*=UTF-8''Alex%20%E2%80%93%20CV.pdf");
    }

    @Test
    void escapesTheUtf8NameAsEncodeUriComponentDoes() {
        assertThat(PdfController.attachment("It's (Ann) + \"Bo\"!~*.pdf"))
                .isEqualTo("attachment; filename=\"It's (Ann) + _Bo_!~*.pdf\"; "
                        + "filename*=UTF-8''It's%20(Ann)%20%2B%20%22Bo%22!~*.pdf");
    }
}
