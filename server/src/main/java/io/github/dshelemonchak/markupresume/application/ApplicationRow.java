package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import java.time.Instant;
import java.util.UUID;

public record ApplicationRow(
        UUID id,
        String company,
        String position,
        String vacancyUrl,
        ApplicationStatus status,
        String resumeSlug,
        Integer sentRevisionNumber,
        boolean resumeDeleted,
        boolean hasLetter,
        Instant appliedAt,
        Instant updatedAt,
        String stack,
        String salaryText,
        String employmentNote,
        String nextStep,
        String comment) {

    static ApplicationRow createdFrom(UUID id, ApplicationFields fields, Instant now) {
        ResumeAddress sent = fields.sentRevision() == null
                ? null
                : ResumeAddress.parse(fields.sentRevision()).orElseThrow();
        return new ApplicationRow(
                id,
                fields.company(),
                fields.position(),
                fields.vacancyUrl(),
                fields.statusOrDefault(),
                sent == null ? null : sent.slug(),
                sent == null ? null : sent.number().getAsInt(),
                false,
                fields.hasLetterOrDefault(),
                fields.appliedAt(),
                now,
                fields.stack(),
                fields.salaryText(),
                fields.employmentNote(),
                fields.nextStep(),
                fields.comment());
    }

    public String sentRevision() {
        return sentRevisionNumber == null ? null : resumeSlug + "@" + sentRevisionNumber;
    }
}
