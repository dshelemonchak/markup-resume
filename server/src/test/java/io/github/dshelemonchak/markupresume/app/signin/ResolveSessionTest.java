package io.github.dshelemonchak.markupresume.app.signin;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.app.testing.InMemorySessionRepository;
import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The same rules as resolveSession in packages/app. */
class ResolveSessionTest {

    private static final String TOKEN = "A".repeat(43);
    private static final Instant SIGNED_IN_AT = Instant.parse("2026-11-02T10:00:00Z");
    private static final Session ALEX =
            new Session(UUID.randomUUID(), new User(UUID.randomUUID(), "Alex"), SIGNED_IN_AT);

    private Instant now;
    private InMemorySessionRepository sessions;
    private ResolveSession resolveSession;

    @BeforeEach
    void setUp() {
        now = SIGNED_IN_AT;
        sessions = new InMemorySessionRepository();
        sessions.add(SessionTokens.hash(TOKEN).orElseThrow(), ALEX, SIGNED_IN_AT.plus(Duration.ofDays(30)));
        resolveSession = new ResolveSession(sessions, new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        });
    }

    @Test
    void findsTheUserBehindASessionCookie() {
        assertThat(resolveSession.resolve(TOKEN)).map(Session::user).contains(ALEX.user());
    }

    @Test
    void findsNobodyWithoutACookieOrForAValueThatIsNotAToken() {
        assertThat(resolveSession.resolve(null)).isEmpty();
        assertThat(resolveSession.resolve("not-a-token")).isEmpty();
        assertThat(sessions.askedIdleSince).isEmpty();
    }

    @Test
    void findsNobodyForAnUnknownToken() {
        assertThat(resolveSession.resolve("B".repeat(43))).isEmpty();
    }

    @Test
    void asksOnlyForSessionsSeenWithinTheIdleTimeout() {
        resolveSession.resolve(TOKEN);

        assertThat(sessions.askedIdleSince).containsExactly(now.minus(Duration.ofDays(7)));
    }

    @Test
    void recordsActivityAtMostEveryFiveMinutes() {
        now = SIGNED_IN_AT.plus(Duration.ofMinutes(4));
        resolveSession.resolve(TOKEN);
        assertThat(sessions.touched).isEmpty();

        now = SIGNED_IN_AT.plus(Duration.ofMinutes(5));
        resolveSession.resolve(TOKEN);
        assertThat(sessions.touched).containsExactly(ALEX.id());

        resolveSession.resolve(TOKEN);
        assertThat(sessions.touched).containsExactly(ALEX.id());
    }
}
