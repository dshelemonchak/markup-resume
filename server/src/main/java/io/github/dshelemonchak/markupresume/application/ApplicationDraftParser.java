package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ApplicationDraftParser {

    static final int MAX_NAME_LENGTH = 200;
    static final int MAX_URL_LENGTH = 2000;
    static final int MAX_LONG_TEXT_LENGTH = 5000;
    static final int MAX_SHORT_TEXT_LENGTH = 500;

    private static final Pattern DATE = Pattern.compile("(?:(\\d{4})-)?(\\d{2})-(\\d{2})");

    record ParsedRow(
            int number,
            ApplicationDraft draft,
            ApplicationFields fields,
            ApplicationResolutionAction resolutionAction,
            UUID resolutionId) {}

    private ApplicationDraftParser() {}

    static ParsedRow parse(int number, ApplicationDraft draft, LocalDate today, List<String> problems) {
        int problemsBefore = problems.size();
        String prefix = "row " + number + ": ";
        String company = text(draft.company(), "company", MAX_NAME_LENGTH, prefix, problems);
        if (company == null) {
            problems.add(prefix + "company is required");
        }
        ApplicationStatus status = status(draft.status(), prefix, problems);
        String position = text(draft.position(), "position", MAX_NAME_LENGTH, prefix, problems);
        String vacancyUrl = vacancyUrl(draft.vacancyUrl(), prefix, problems);
        Instant appliedAt = appliedAt(draft.appliedAt(), today, prefix, problems);
        String stack = text(draft.stack(), "stack", MAX_SHORT_TEXT_LENGTH, prefix, problems);
        String salaryText = text(draft.salaryText(), "salaryText", MAX_SHORT_TEXT_LENGTH, prefix, problems);
        String employmentNote = text(draft.employmentNote(), "employmentNote", MAX_SHORT_TEXT_LENGTH, prefix, problems);
        String nextStep = text(draft.nextStep(), "nextStep", MAX_LONG_TEXT_LENGTH, prefix, problems);
        String comment = text(draft.comment(), "comment", MAX_LONG_TEXT_LENGTH, prefix, problems);
        String sentRevision = sentRevision(draft.sentRevision(), prefix, problems);
        ApplicationResolutionAction action = null;
        UUID resolutionId = null;
        if (draft.resolution() != null) {
            action = ApplicationResolutionAction.parse(draft.resolution().action())
                    .orElse(null);
            if (action == null) {
                problems.add(prefix + "resolution.action must be update, skip or createAnyway");
            }
            resolutionId = resolutionId(draft.resolution().id(), action, prefix, problems);
        }
        if (problems.size() > problemsBefore) {
            return null;
        }
        return new ParsedRow(
                number,
                draft,
                new ApplicationFields(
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
                        draft.hasLetter(),
                        sentRevision,
                        null,
                        null),
                action,
                resolutionId);
    }

    private static ApplicationStatus status(String value, String prefix, List<String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Optional<ApplicationStatus> status = ApplicationStatus.parse(value.strip());
        if (status.isEmpty()) {
            problems.add(prefix + "status must be one of saved, applied, interview, offer, rejected, noReply");
        }
        return status.orElse(null);
    }

    private static String text(String value, String name, int limit, String prefix, List<String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > limit) {
            problems.add(prefix + name + " is longer than " + limit + " characters");
        }
        return stripped;
    }

    private static String vacancyUrl(String value, String prefix, List<String> problems) {
        String url = text(value, "vacancyUrl", MAX_URL_LENGTH, prefix, problems);
        if (url == null) {
            return null;
        }
        try {
            URI uri = new URI(url);
            boolean web = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            if (!web || uri.getHost() == null) {
                problems.add(prefix + "vacancyUrl must be an http or https URL");
            }
        } catch (URISyntaxException notAUri) {
            problems.add(prefix + "vacancyUrl must be an http or https URL");
        }
        return url;
    }

    private static Instant appliedAt(String value, LocalDate today, String prefix, List<String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Matcher date = DATE.matcher(value.strip());
        if (!date.matches()) {
            problems.add(prefix + "appliedAt must be yyyy-MM-dd, or MM-dd for the current year");
            return null;
        }
        try {
            int year = date.group(1) == null ? today.getYear() : Integer.parseInt(date.group(1));
            LocalDate day = LocalDate.of(year, Integer.parseInt(date.group(2)), Integer.parseInt(date.group(3)));
            if (day.isAfter(today)) {
                problems.add(prefix + "appliedAt " + day + " is in the future");
                return null;
            }
            return day.atStartOfDay().toInstant(ZoneOffset.UTC);
        } catch (DateTimeException noSuchDay) {
            problems.add(prefix + "appliedAt is not a real date");
            return null;
        }
    }

    private static String sentRevision(String value, String prefix, List<String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        var address = ResumeAddress.parse(value.strip());
        if (address.isEmpty() || address.get().number().isEmpty()) {
            problems.add(prefix + "sentRevision must look like slug@number");
            return null;
        }
        return value.strip();
    }

    private static UUID resolutionId(
            String value, ApplicationResolutionAction action, String prefix, List<String> problems) {
        if (action != ApplicationResolutionAction.UPDATE) {
            return null;
        }
        try {
            return UUID.fromString(value == null ? "" : value.strip());
        } catch (IllegalArgumentException notAnId) {
            problems.add(prefix + "resolution.id is required for update and must be an id from list_applications");
            return null;
        }
    }
}
