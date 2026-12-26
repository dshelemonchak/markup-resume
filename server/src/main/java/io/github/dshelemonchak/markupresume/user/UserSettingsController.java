package io.github.dshelemonchak.markupresume.user;

import io.github.dshelemonchak.markupresume.error.JsonErrors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class UserSettingsController {

    private final UserService userService;

    UserSettingsController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/api/v1/user/settings")
    UserSettings settings(@AuthenticationPrincipal CurrentUser user) {
        return new UserSettings(userService.defaultTemplate(user.id()));
    }

    @PutMapping("/api/v1/user/settings")
    ResponseEntity<Object> changeSettings(
            @AuthenticationPrincipal CurrentUser user, @RequestBody UserSettings settings) {
        if (!userService.changeDefaultTemplate(user.id(), settings.defaultTemplate())) {
            return JsonErrors.response(
                    HttpStatus.UNPROCESSABLE_CONTENT.value(), new FailureResponse("unknown-template"));
        }
        return ResponseEntity.ok(settings);
    }

    record UserSettings(String defaultTemplate) {}

    record FailureResponse(String error) {}
}
