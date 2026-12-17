package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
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
    List<ApplicationView> applications(@AuthenticationPrincipal CurrentUser user) {
        return applicationService.list(user.id()).stream()
                .map(ApplicationView::of)
                .toList();
    }
}
