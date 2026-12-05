package io.github.dshelemonchak.markupresume.signin;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** POST /auth/logout, as the Node app answers it; SameOriginFilter has already checked the Origin. */
@RestController
class SignOutController {

    private static final Logger log = LoggerFactory.getLogger(SignOutController.class);

    private final SessionService sessionService;

    SignOutController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/auth/logout")
    ResponseEntity<Void> signOut(
            @CookieValue(name = SessionAuthenticationFilter.SESSION_COOKIE, required = false) String sessionToken) {
        sessionService.end(sessionToken);
        log.info("Signed out");
        return ResponseEntity.noContent()
                .header(
                        HttpHeaders.SET_COOKIE,
                        SignInCookies.cleared(SessionAuthenticationFilter.SESSION_COOKIE)
                                .toString())
                .build();
    }
}
