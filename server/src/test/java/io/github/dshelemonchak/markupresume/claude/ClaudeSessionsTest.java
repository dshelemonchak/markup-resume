package io.github.dshelemonchak.markupresume.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.dshelemonchak.markupresume.events.LiveEvents;
import io.github.dshelemonchak.markupresume.oauth.OAuthConnections;
import io.github.dshelemonchak.markupresume.oauth.OAuthConnections.OAuthConnection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaudeSessionsTest {

    private static final Instant START = Instant.parse("2026-12-13T10:00:00Z");
    private static final UUID ALEX = UUID.randomUUID();
    private static final UUID SAM = UUID.randomUUID();

    private final LiveEvents liveEvents = mock(LiveEvents.class);
    private final Clock clock = mock(Clock.class);
    private final OAuthConnections oauthConnections = mock(OAuthConnections.class);
    private final ClaudeSessions claudeSessions = new ClaudeSessions(oauthConnections, liveEvents, clock);

    @Test
    void showsTheClientOfTheHandshakeAndItsLastToolCallToItsUserOnly() {
        at(START);
        claudeSessions.initialized(ALEX, "local", "claude-code", "2.1.0");
        at(START.plusSeconds(30));
        claudeSessions.toolCalled(ALEX, "local");

        assertThat(claudeSessions.list(ALEX))
                .containsExactly(new ClaudeSession("local", "claude-code", "2.1.0", START, START.plusSeconds(30)));
        assertThat(claudeSessions.list(SAM)).isEmpty();
    }

    @Test
    void announcesWhatTheUiShowsButNotEveryRequest() {
        at(START);
        claudeSessions.seen(ALEX, "local");
        verify(liveEvents).claudeChanged(ALEX);
        clearInvocations(liveEvents);

        claudeSessions.seen(ALEX, "local");
        verify(liveEvents, never()).claudeChanged(ALEX);

        claudeSessions.toolCalled(ALEX, "local");
        verify(liveEvents).claudeChanged(ALEX);
    }

    @Test
    void forgetsAClientAfterItsIdleTimeAndSaysSo() {
        at(START);
        claudeSessions.initialized(ALEX, "local", "claude-ai", null);
        at(START.plus(ClaudeSessions.IDLE).minusSeconds(1));
        claudeSessions.forgetIdle();
        assertThat(claudeSessions.list(ALEX)).hasSize(1);
        clearInvocations(liveEvents);

        at(START.plus(ClaudeSessions.IDLE).plus(Duration.ofMinutes(1)));
        claudeSessions.forgetIdle();

        assertThat(claudeSessions.list(ALEX)).isEqualTo(List.of());
        verify(liveEvents).claudeChanged(ALEX);
    }

    @Test
    void showsAnOAuthConnectionByItsRegistrationUntilItsHandshakeAndKeepsItWhileItLives() {
        when(oauthConnections.live(ALEX)).thenReturn(List.of(new OAuthConnection("authorization-1", "Claude", START)));
        assertThat(claudeSessions.list(ALEX))
                .containsExactly(new ClaudeSession("authorization-1", "Claude", null, START, null));

        at(START.plusSeconds(60));
        claudeSessions.initialized(ALEX, "authorization-1", "claude-ai", "1.0");
        claudeSessions.toolCalled(ALEX, "authorization-1");
        at(START.plus(ClaudeSessions.IDLE).plus(Duration.ofHours(1)));
        claudeSessions.forgetIdle();

        assertThat(claudeSessions.list(ALEX))
                .containsExactly(
                        new ClaudeSession("authorization-1", "claude-ai", "1.0", START, START.plusSeconds(60)));
    }

    private void at(Instant now) {
        when(clock.instant()).thenReturn(now);
    }
}
