package io.github.dshelemonchak.markupresume.application;

import java.time.Instant;
import java.util.UUID;

record ApplicationRow(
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
        String comment) {}
