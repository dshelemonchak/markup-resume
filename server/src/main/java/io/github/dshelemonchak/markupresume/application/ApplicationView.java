package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.time.WireTime;
import java.time.Instant;

public record ApplicationView(
        String id,
        String company,
        String position,
        String vacancyUrl,
        ApplicationStatus status,
        String sentRevision,
        boolean resumeDeleted,
        boolean hasLetter,
        String appliedAt,
        String updatedAt,
        String stack,
        String salaryText,
        String employmentNote,
        String nextStep,
        String comment) {

    public static ApplicationView of(ApplicationRow row) {
        return new ApplicationView(
                row.id().toString(),
                row.company(),
                row.position(),
                row.vacancyUrl(),
                row.status(),
                row.sentRevision(),
                row.resumeDeleted(),
                row.hasLetter(),
                formatted(row.appliedAt()),
                formatted(row.updatedAt()),
                row.stack(),
                row.salaryText(),
                row.employmentNote(),
                row.nextStep(),
                row.comment());
    }

    private static String formatted(Instant instant) {
        return instant == null ? null : WireTime.ISO_MILLIS.format(instant);
    }
}
