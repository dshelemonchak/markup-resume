package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class ResumeControllerTest {

    static final String DOCUMENT_POLICY = "sandbox allow-same-origin; default-src 'none'; style-src 'unsafe-inline';"
            + " font-src 'self'; img-src 'self'; base-uri 'none'; frame-ancestors 'self'";

    @Test
    void servesTheDocumentUnderAPolicyThatLoadsNothingFromElsewhere() {
        ResumeService resumeService = mock(ResumeService.class);
        given(resumeService.readDocument(any(), any(), any()))
                .willReturn(new ResumeDocumentResult.Found("<!doctype html>", 1, 1));

        ResponseEntity<Object> response = new ResumeController(resumeService)
                .document(new CurrentUser(UUID.randomUUID(), "Alex"), "senior-angular", null);

        assertThat(response.getHeaders().getFirst("Content-Security-Policy")).isEqualTo(DOCUMENT_POLICY);
    }
}
