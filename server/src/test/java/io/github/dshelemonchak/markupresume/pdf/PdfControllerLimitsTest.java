package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class PdfControllerLimitsTest {

    private final PdfExportService pdfExportService = mock(PdfExportService.class);
    private final PdfController controller = new PdfController(pdfExportService);
    private final CurrentUser alex = new CurrentUser(UUID.randomUUID(), "Alex");

    private ResponseEntity<Object> answerTo(PdfExportResult result) throws Exception {
        given(pdfExportService.export(any(), anyString(), any())).willReturn(result);
        return controller.pdf(alex, "cv", null, null);
    }

    @Test
    void answersRateLimitedWith429AndRetryAfter() throws Exception {
        ResponseEntity<Object> response = answerTo(new PdfExportResult.RateLimited(Duration.ofSeconds(42)));

        assertThat(response.getStatusCode().value()).isEqualTo(429);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("42");
        assertThat(response.getBody()).isEqualTo(new PdfController.FailureResponse("pdf-rate-limited"));
    }

    @Test
    void answersBusyWith503AndRetryAfter() throws Exception {
        ResponseEntity<Object> response = answerTo(new PdfExportResult.Busy(Duration.ofSeconds(5)));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
        assertThat(response.getBody()).isEqualTo(new PdfController.FailureResponse("pdf-busy"));
    }
}
