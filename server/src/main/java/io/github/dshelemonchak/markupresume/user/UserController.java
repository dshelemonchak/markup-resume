package io.github.dshelemonchak.markupresume.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user, as the Node app's GET /api/v1/user answers it (ADR-0027). */
@RestController
class UserController {

    @GetMapping("/api/v1/user")
    UserResponse user(@AuthenticationPrincipal CurrentUser user) {
        return new UserResponse(user.name());
    }

    /** The name may be missing: the identity provider does not promise one. */
    record UserResponse(String name) {}
}
