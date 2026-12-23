package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import io.github.dshelemonchak.markupresume.user.User;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

class ResumeWriteLimitsTest {

    private static final String DOCUMENT = "{\"title\":\"Senior Angular\",\"template\":\"classic\",\"person\":"
            + "{\"name\":\"Alex\",\"headline\":null,\"contacts\":[]},\"sections\":[]}";
    private static final ResumeContent CONTENT =
            new ResumeContent("Senior Angular", "classic", new Person("Alex", null, List.of()), List.of());
    private static final ResumeDocumentValidation INVALID =
            new ResumeDocumentValidation.Invalid(List.of(new ResumeProblem(null, ResumeProblem.Code.MALFORMED, "bad")));

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final ResumeRepository resumeRepository = mock(ResumeRepository.class);
    private final ResumeDocumentValidator validator = mock(ResumeDocumentValidator.class);
    private final MovableClock clock = new MovableClock();
    private final UUID alex = UUID.randomUUID();
    private final UUID sam = UUID.randomUUID();
    private final ResumeService resumeService = new ResumeService(
            resumeRepository,
            mock(ResumeRevisionRepository.class),
            mock(ResumeRenderer.class),
            validator,
            clock,
            mock(EntityManager.class),
            mock(ApplicationEventPublisher.class),
            TransactionOperations.withoutTransaction(),
            Duration.ofMillis(200));

    @Test
    void refusesTheThirtyFirstWriteInTheWindowUntilTheWindowEnds() {
        given(validator.validate(anyString())).willReturn(INVALID);
        for (int i = 0; i < 30; i++) {
            assertThat(create(alex)).isInstanceOf(ResumeRejection.InvalidDocument.class);
        }

        assertThat(create(alex)).isEqualTo(new ResumeLimitReached.RateLimited(Duration.ofMinutes(10)));
        assertThat(save(alex, "senior-angular")).isEqualTo(new ResumeLimitReached.RateLimited(Duration.ofMinutes(10)));
        assertThat(create(sam)).isInstanceOf(ResumeRejection.InvalidDocument.class);
        verify(validator, times(31)).validate(anyString());

        clock.advance(Duration.ofMinutes(10));
        assertThat(create(alex)).isInstanceOf(ResumeRejection.InvalidDocument.class);
    }

    @Test
    void countsTheUsersSavesApartFromOtherWrites() {
        given(validator.validate(anyString())).willReturn(INVALID);
        for (int i = 0; i < 30; i++) {
            create(alex);
        }
        for (int i = 0; i < 30; i++) {
            assertThat(edit(alex)).isInstanceOf(ResumeRejection.InvalidDocument.class);
        }

        assertThat(edit(alex)).isEqualTo(new ResumeLimitReached.RateLimited(Duration.ofMinutes(10)));
        assertThat(create(alex)).isInstanceOf(ResumeLimitReached.RateLimited.class);
        for (int i = 0; i < 31; i++) {
            edit(sam);
        }
        assertThat(create(sam)).isInstanceOf(ResumeRejection.InvalidDocument.class);
    }

    @Test
    void countsInvalidUnchangedAndMisaddressedWritesAsAttempts() {
        given(validator.validate(anyString()))
                .willReturn(new ResumeDocumentValidation.Valid(CONTENT, DOCUMENT, new TemplateRef("classic", "1.0.0")));
        given(resumeRepository.findAndLockByOwnerIdAndSlug(alex, "senior-angular"))
                .willReturn(Optional.of(seniorAngular()));
        for (int i = 0; i < 10; i++) {
            assertThat(save(alex, "senior-angular")).isEqualTo(new ResumeSaveResult.Unchanged(1));
            assertThat(save(alex, "Senior Angular")).isEqualTo(new ResumeRejection.InvalidSlug());
        }
        given(validator.validate(anyString())).willReturn(INVALID);
        for (int i = 0; i < 10; i++) {
            assertThat(save(alex, "senior-angular")).isInstanceOf(ResumeRejection.InvalidDocument.class);
        }

        assertThat(save(alex, "senior-angular")).isInstanceOf(ResumeLimitReached.RateLimited.class);
    }

    @Test
    void answersBusyWhenTwoValidationsHoldBothTurns() throws Exception {
        CountDownLatch validating = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        given(validator.validate(anyString())).willAnswer(call -> {
            validating.countDown();
            release.await();
            return INVALID;
        });
        CompletableFuture<ResumeCreateResult> first = CompletableFuture.supplyAsync(() -> create(alex));
        CompletableFuture<ResumeCreateResult> second = CompletableFuture.supplyAsync(() -> create(sam));
        assertThat(validating.await(5, TimeUnit.SECONDS)).isTrue();

        long started = System.nanoTime();
        ResumeCreateResult third = create(UUID.randomUUID());

        assertThat(third).isEqualTo(new ResumeLimitReached.Busy(Duration.ofSeconds(5)));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(150));
        release.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isInstanceOf(ResumeRejection.InvalidDocument.class);
        assertThat(second.get(5, TimeUnit.SECONDS)).isInstanceOf(ResumeRejection.InvalidDocument.class);
        given(validator.validate(anyString())).willReturn(INVALID);
        assertThat(create(UUID.randomUUID())).isInstanceOf(ResumeRejection.InvalidDocument.class);
    }

    @Test
    void givesTheTurnBackWhenTheValidatorThrows() {
        given(validator.validate(anyString()))
                .willThrow(new IllegalStateException("parser died"))
                .willThrow(new IllegalStateException("parser died"))
                .willReturn(INVALID);

        assertThatThrownBy(() -> create(alex)).hasMessage("parser died");
        assertThatThrownBy(() -> create(alex)).hasMessage("parser died");

        assertThat(create(alex)).isInstanceOf(ResumeRejection.InvalidDocument.class);
    }

    private ResumeCreateResult create(UUID owner) {
        return resumeService.createDocument(owner, "senior-angular", DOCUMENT, RevisionAuthor.CLAUDE);
    }

    private ResumeSaveResult save(UUID owner, String address) {
        return resumeService.saveDocument(owner, address, DOCUMENT, RevisionAuthor.CLAUDE);
    }

    private ResumeEditResult edit(UUID owner) {
        return resumeService.saveEdit(owner, "senior-angular", 1, 1, DOCUMENT);
    }

    private Resume seniorAngular() {
        Instant now = clock.instant();
        Resume resume = new Resume(new User(alex, "Alex"), "senior-angular", "Senior Angular", now);
        resume.takeAsCurrent(
                new ResumeRevision(resume, 1, null, RevisionAuthor.USER, DOCUMENT, new TemplateRef("classic", "1.0.0")),
                "Senior Angular",
                now);
        return resume;
    }
}
