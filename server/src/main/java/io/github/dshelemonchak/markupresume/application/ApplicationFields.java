package io.github.dshelemonchak.markupresume.application;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

record ApplicationFields(
        String company,
        String position,
        String vacancyUrl,
        ApplicationStatus status,
        Instant appliedAt,
        String stack,
        String salaryText,
        String employmentNote,
        String nextStep,
        String comment,
        Boolean hasLetter,
        String sentRevision,
        UUID resumeId,
        UUID sentRevisionId) {

    ApplicationFields sentTo(UUID resume, UUID revision) {
        return new ApplicationFields(
                company,
                position,
                vacancyUrl,
                status,
                appliedAt,
                stack,
                salaryText,
                employmentNote,
                nextStep,
                comment,
                hasLetter,
                sentRevision,
                resume,
                revision);
    }

    ApplicationStatus statusOrDefault() {
        return status == null ? ApplicationStatus.SAVED : status;
    }

    boolean hasLetterOrDefault() {
        return hasLetter != null && hasLetter;
    }

    boolean canBeMatchedByKey() {
        return position != null && appliedAt != null;
    }

    boolean sameCompanyAs(ApplicationRow row) {
        return Objects.equals(normalized(company), normalized(row.company()));
    }

    boolean sameKeyAs(ApplicationRow row) {
        return canBeMatchedByKey()
                && sameCompanyAs(row)
                && Objects.equals(normalized(position), normalized(row.position()))
                && sameDayAs(row.appliedAt());
    }

    boolean providedFieldsMatch(ApplicationRow row) {
        return sameCompanyAs(row)
                && (position == null || Objects.equals(normalized(position), normalized(row.position())))
                && (appliedAt == null || sameDayAs(row.appliedAt()))
                && (vacancyUrl == null || vacancyUrl.equals(row.vacancyUrl()))
                && (status == null || status == row.status())
                && (stack == null || stack.equals(row.stack()))
                && (salaryText == null || salaryText.equals(row.salaryText()))
                && (employmentNote == null || employmentNote.equals(row.employmentNote()))
                && (nextStep == null || nextStep.equals(row.nextStep()))
                && (comment == null || comment.equals(row.comment()))
                && (hasLetter == null || hasLetter == row.hasLetter())
                && (sentRevision == null || sentRevision.equals(row.sentRevision()));
    }

    private boolean sameDayAs(Instant other) {
        return other != null
                && appliedAt
                        .atOffset(ZoneOffset.UTC)
                        .toLocalDate()
                        .equals(other.atOffset(ZoneOffset.UTC).toLocalDate());
    }

    boolean sameContentAs(ApplicationRow row) {
        return company.equals(row.company())
                && Objects.equals(position, row.position())
                && Objects.equals(vacancyUrl, row.vacancyUrl())
                && statusOrDefault() == row.status()
                && Objects.equals(stack, row.stack())
                && Objects.equals(salaryText, row.salaryText())
                && Objects.equals(employmentNote, row.employmentNote())
                && Objects.equals(nextStep, row.nextStep())
                && Objects.equals(comment, row.comment())
                && hasLetterOrDefault() == row.hasLetter()
                && Objects.equals(sentRevision, row.sentRevision());
    }

    private static String normalized(String value) {
        return value == null ? null : value.strip().toLowerCase(Locale.ROOT);
    }
}
