package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class ResumeDraftRendererTest {

    private static final String TEMPLATES = "../packages/styles/templates";

    private static final String NOTHING_TYPED = """
            {"template": "%s", "person": {"contacts": [{"kind": "EMAIL"}]}, "sections": [
              {"type": "summary", "paragraphs": [""]},
              {"type": "skills", "items": [{"skills": [""]}]},
              {"type": "education", "items": [{"degrees": [{}]}]},
              {"type": "experience", "items": [{"projects": [{"achievements": [""]}]}]},
              {"type": "projects", "items": [{"projects": [{"achievements": []}]}]},
              {"type": "languages", "items": [""]}
            ]}
            """;

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final ResumeDocumentValidator validator = mock(ResumeDocumentValidator.class);
    private final ResumeDraftRenderer draftRenderer =
            new ResumeDraftRenderer(validator, mock(ResumeRenderer.class), clock, Duration.ofMillis(200));
    private final UUID alex = UUID.randomUUID();

    private static final ResumeDraftCheck INVALID = new ResumeDraftCheck.Invalid(List.of());

    @Test
    void refusesTheHundredAndTwentyFirstRenderOfAMinute() {
        given(validator.checkDraft(anyString())).willReturn(INVALID);
        for (int i = 0; i < 120; i++) {
            assertThat(render(alex)).isInstanceOf(ResumeDraftRendering.Invalid.class);
        }

        assertThat(render(alex)).isEqualTo(new ResumeDraftRendering.RateLimited(Duration.ofMinutes(1)));
        assertThat(render(UUID.randomUUID())).isInstanceOf(ResumeDraftRendering.Invalid.class);
    }

    @Test
    void answersBusyWhileTwoRendersHoldBothTurns() throws Exception {
        CountDownLatch checking = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        given(validator.checkDraft(anyString())).willAnswer(call -> {
            checking.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return INVALID;
        });
        CompletableFuture<ResumeDraftRendering> first = CompletableFuture.supplyAsync(() -> render(alex));
        CompletableFuture<ResumeDraftRendering> second = CompletableFuture.supplyAsync(() -> render(alex));
        try {
            assertThat(checking.await(5, TimeUnit.SECONDS)).isTrue();

            assertThat(render(alex)).isEqualTo(new ResumeDraftRendering.Busy(Duration.ofSeconds(1)));
        } finally {
            release.countDown();
        }

        assertThat(first.get(5, TimeUnit.SECONDS)).isInstanceOf(ResumeDraftRendering.Invalid.class);
        assertThat(second.get(5, TimeUnit.SECONDS)).isInstanceOf(ResumeDraftRendering.Invalid.class);
    }

    @Test
    void givesTheTurnBackAfterAFailure() {
        given(validator.checkDraft(anyString()))
                .willThrow(new IllegalStateException("parser died"))
                .willThrow(new IllegalStateException("parser died"))
                .willReturn(INVALID);

        assertThatThrownBy(() -> render(alex)).hasMessage("parser died");
        assertThatThrownBy(() -> render(alex)).hasMessage("parser died");

        assertThat(render(alex)).isInstanceOf(ResumeDraftRendering.Invalid.class);
    }

    @Test
    void printsNothingForTextThatIsNotTypedYet() {
        TemplateLibrary templates = new TemplateLibrary(TEMPLATES, "../packages/styles/ats");
        ResumeDraftRenderer real = new ResumeDraftRenderer(
                new ResumeDocumentValidator(templates), new ResumeRenderer(templates, TEMPLATES), clock);

        for (String template : templates.names()) {
            for (TemplateVariant variant : TemplateVariant.values()) {
                ResumeDraftRendering result = real.render(alex, NOTHING_TYPED.formatted(template), variant);

                assertThat(result).isInstanceOf(ResumeDraftRendering.Rendered.class);
                String html = ((ResumeDraftRendering.Rendered) result).html();
                assertThat(Jsoup.parse(html).body().text())
                        .as(template + " " + variant)
                        .doesNotContain("null", ":");
            }
        }
    }

    private ResumeDraftRendering render(UUID owner) {
        return draftRenderer.render(owner, "{}", TemplateVariant.VISUAL);
    }
}
