package io.github.dshelemonchak.markupresume.events;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** The event stream the UI listens on, as the Node app's GET /api/v1/events. */
@RestController
class EventStreamController {

    private final LiveEvents liveEvents;

    EventStreamController(LiveEvents liveEvents) {
        this.liveEvents = liveEvents;
    }

    @GetMapping("/api/v1/events")
    SseEmitter events(@AuthenticationPrincipal CurrentUser user) {
        return liveEvents.openStream(user.id());
    }
}
