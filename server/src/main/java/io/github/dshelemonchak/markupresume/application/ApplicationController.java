package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.time.WireTime;
import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ApplicationController {

    private final ApplicationService applicationService;

    ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping("/api/v1/applications")
    List<ApplicationResponse> applications(@AuthenticationPrincipal CurrentUser user) {
        return applicationService.list(user.id()).stream()
                .map(ApplicationResponse::of)
                .toList();
    }

    record ApplicationResponse(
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

        static ApplicationResponse of(ApplicationRow row) {
            boolean revisionSent = row.sentRevisionNumber() != null;
            return new ApplicationResponse(
                    row.id().toString(),
                    row.company(),
                    row.position(),
                    row.vacancyUrl(),
                    row.status(),
                    revisionSent ? row.resumeSlug() + "@" + row.sentRevisionNumber() : null,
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
}
