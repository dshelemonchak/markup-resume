package io.github.dshelemonchak.markupresume.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import io.github.dshelemonchak.markupresume.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The same rules as resolveSession in packages/app. */
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    private static final String TOKEN = "A".repeat(43);
    private static final Instant SIGNED_IN_AT = Instant.parse("2026-11-02T10:00:00Z");
    private static final User ALEX = new User(UUID.randomUUID(), "Alex");

    @Mock
    private SessionRepository sessionRepository;

    @Test
    void findsTheUserBehindASessionCookie() {
        Session session = sessionLastSeenAt(SIGNED_IN_AT);
        given(sessionRepository.findActive(any(), any(), any())).willReturn(Optional.of(session));

        assertThat(serviceAt(SIGNED_IN_AT).resolve(TOKEN)).contains(new CurrentUser(ALEX.getId(), "Alex"));
    }

    @Test
    void findsNobodyWithoutACookieOrForAValueThatIsNotAToken() {
        SessionService sessionService = serviceAt(SIGNED_IN_AT);

        assertThat(sessionService.resolve(null)).isEmpty();
        assertThat(sessionService.resolve("not-a-token")).isEmpty();
        verifyNoInteractions(sessionRepository);
    }

    @Test
    void findsNobodyForAnUnknownToken() {
        given(sessionRepository.findActive(any(), any(), any())).willReturn(Optional.empty());

        assertThat(serviceAt(SIGNED_IN_AT).resolve(TOKEN)).isEmpty();
    }

    @Test
    void asksOnlyForSessionsSeenWithinTheIdleTimeout() {
        given(sessionRepository.findActive(any(), any(), any())).willReturn(Optional.empty());

        serviceAt(SIGNED_IN_AT).resolve(TOKEN);

        verify(sessionRepository)
                .findActive(
                        SessionTokens.hash(TOKEN).orElseThrow(), SIGNED_IN_AT, SIGNED_IN_AT.minus(Duration.ofDays(7)));
    }

    @Test
    void recordsActivityAtMostEveryFiveMinutes() {
        Session session = sessionLastSeenAt(SIGNED_IN_AT);
        given(sessionRepository.findActive(any(), any(), any())).willReturn(Optional.of(session));

        serviceAt(SIGNED_IN_AT.plus(Duration.ofMinutes(4))).resolve(TOKEN);
        assertThat(session.getLastSeenAt()).isEqualTo(SIGNED_IN_AT);

        Instant fiveMinutesOn = SIGNED_IN_AT.plus(Duration.ofMinutes(5));
        serviceAt(fiveMinutesOn).resolve(TOKEN);
        assertThat(session.getLastSeenAt()).isEqualTo(fiveMinutesOn);
    }

    private SessionService serviceAt(Instant now) {
        return new SessionService(sessionRepository, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static Session sessionLastSeenAt(Instant lastSeenAt) {
        return new Session(
                UUID.randomUUID(),
                SessionTokens.hash(TOKEN).orElseThrow(),
                lastSeenAt,
                SIGNED_IN_AT.plus(Duration.ofDays(30)),
                ALEX);
    }
}
