package io.github.dshelemonchak.markupresume.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplicationFieldsTest {

    private static final Instant MARCH_FIFTH = Instant.parse("2026-03-05T00:00:00Z");

    @Test
    void keyIgnoresCaseSurroundingSpacesAndTheTimeOfDay() {
        ApplicationRow stored = stored(" ACME ", "senior DEV", Instant.parse("2026-03-05T15:30:00Z"));

        assertThat(fields("acme", "Senior Dev", MARCH_FIFTH).sameKeyAs(stored)).isTrue();
    }

    @Test
    void keyDiffersByCompanyPositionOrDay() {
        ApplicationRow stored = stored("Acme", "Dev", MARCH_FIFTH);

        assertThat(fields("Other", "Dev", MARCH_FIFTH).sameKeyAs(stored)).isFalse();
        assertThat(fields("Acme", "Lead", MARCH_FIFTH).sameKeyAs(stored)).isFalse();
        assertThat(fields("Acme", "Dev", Instant.parse("2026-03-06T00:00:00Z")).sameKeyAs(stored))
                .isFalse();
    }

    @Test
    void rowWithoutPositionOrDateHasNoKey() {
        ApplicationRow stored = stored("Acme", "Dev", MARCH_FIFTH);

        assertThat(fields("Acme", null, MARCH_FIFTH).sameKeyAs(stored)).isFalse();
        assertThat(fields("Acme", "Dev", null).sameKeyAs(stored)).isFalse();
        assertThat(fields("Acme", null, null).sameCompanyAs(stored)).isTrue();
    }

    @Test
    void sameContentTreatsMissingStatusAsSavedAndMissingLetterAsFalse() {
        assertThat(fields("Acme", "Dev", MARCH_FIFTH).sameContentAs(stored("Acme", "Dev", MARCH_FIFTH)))
                .isTrue();
        assertThat(fields("Acme", "Dev", MARCH_FIFTH)
                        .sameContentAs(withStatus(stored("Acme", "Dev", MARCH_FIFTH), ApplicationStatus.APPLIED)))
                .isFalse();
    }

    private static ApplicationFields fields(String company, String position, Instant appliedAt) {
        return new ApplicationFields(
                company, position, null, null, appliedAt, null, null, null, null, null, null, null, null, null);
    }

    private static ApplicationRow stored(String company, String position, Instant appliedAt) {
        return new ApplicationRow(
                UUID.randomUUID(),
                company,
                position,
                null,
                ApplicationStatus.SAVED,
                null,
                null,
                false,
                false,
                appliedAt,
                appliedAt,
                null,
                null,
                null,
                null,
                null);
    }

    private static ApplicationRow withStatus(ApplicationRow row, ApplicationStatus status) {
        return new ApplicationRow(
                row.id(),
                row.company(),
                row.position(),
                row.vacancyUrl(),
                status,
                row.resumeSlug(),
                row.sentRevisionNumber(),
                row.resumeDeleted(),
                row.hasLetter(),
                row.appliedAt(),
                row.updatedAt(),
                row.stack(),
                row.salaryText(),
                row.employmentNote(),
                row.nextStep(),
                row.comment());
    }
}
