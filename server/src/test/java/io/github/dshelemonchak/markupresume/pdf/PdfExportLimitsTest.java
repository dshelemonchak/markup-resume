package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.resume.ResumeDocumentResult;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PdfExportLimitsTest {

    private static final byte[] PDF = {37, 80, 68, 70};
    private static final ChromePdfRenderer.RenderedResume RENDERED =
            new ChromePdfRenderer.RenderedResume(PDF, new PageSnapshot("CV", List.of(), List.of()));

    private final ResumeService resumeService = mock(ResumeService.class);
    private final ChromePdfRenderer renderer = mock(ChromePdfRenderer.class);
    private final PopplerPdfInspector inspector = mock(PopplerPdfInspector.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final UUID alex = UUID.randomUUID();
    private final UUID sam = UUID.randomUUID();
    private PdfExportService service;

    @BeforeEach
    void stubTheCollaborators() throws Exception {
        given(renderer.isAvailable()).willReturn(true);
        given(renderer.render(anyString())).willReturn(RENDERED);
        given(inspector.inspect(any())).willReturn(new PdfFacts(List.of(), "", List.of()));
        given(resumeService.readDocument(any(), anyString(), any()))
                .willReturn(new ResumeDocumentResult.Found("<html></html>", 1, 1));
        service = new PdfExportService(resumeService, renderer, inspector, clock, Duration.ofMillis(200));
    }

    private PdfExportResult export(UUID owner) throws Exception {
        return service.export(owner, "cv", TemplateVariant.VISUAL);
    }

    @Test
    void refusesTheEleventhExportInTheWindowWithTheWholeWindowToWait() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(export(alex)).isInstanceOf(PdfExportResult.Exported.class);
        }

        assertThat(export(alex)).isEqualTo(new PdfExportResult.RateLimited(Duration.ofMinutes(10)));
        assertThat(export(sam)).isInstanceOf(PdfExportResult.Exported.class);
    }

    @Test
    void countsAttemptBeforeReadingTheDocument() throws Exception {
        for (int i = 0; i < 11; i++) {
            export(alex);
        }

        org.mockito.Mockito.verify(resumeService, org.mockito.Mockito.times(10))
                .readDocument(any(), anyString(), any());
    }

    @Test
    void answersBusyWhenAnotherRenderHoldsTheSlot() throws Exception {
        CountDownLatch rendering = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        given(renderer.render(anyString())).willAnswer(call -> {
            rendering.countDown();
            release.await();
            return RENDERED;
        });
        CompletableFuture<PdfExportResult> first = CompletableFuture.supplyAsync(() -> {
            try {
                return export(alex);
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
        assertThat(rendering.await(5, TimeUnit.SECONDS)).isTrue();

        long started = System.nanoTime();
        PdfExportResult second = export(sam);

        assertThat(second).isEqualTo(new PdfExportResult.Busy(Duration.ofSeconds(5)));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(150));
        release.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isInstanceOf(PdfExportResult.Exported.class);
    }

    @Test
    void releasesTheSlotWhenARenderThrows() throws Exception {
        given(renderer.render(anyString()))
                .willThrow(new IOException("chrome died"))
                .willReturn(RENDERED);

        assertThatThrownBy(() -> export(alex)).isInstanceOf(IOException.class);

        assertThat(export(sam)).isInstanceOf(PdfExportResult.Exported.class);
    }
}
