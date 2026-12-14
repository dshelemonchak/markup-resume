package io.github.dshelemonchak.markupresume.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class FixedWindowCounterTest {

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovableClock clock = new MovableClock();

    @Test
    void refusesAttemptsPastTheLimitAndSaysWhenToRetryRoundedUp() {
        FixedWindowCounter<String> counter = new FixedWindowCounter<>(2, Duration.ofMinutes(10), clock);

        assertThat(counter.countAttempt("a")).isEmpty();
        assertThat(counter.countAttempt("a")).isEmpty();
        clock.advance(Duration.ofMillis(1_500));

        assertThat(counter.countAttempt("a")).contains(Duration.ofSeconds(599));
    }

    @Test
    void startsANewWindowWhenTheOldOneEnds() {
        FixedWindowCounter<String> counter = new FixedWindowCounter<>(1, Duration.ofMinutes(10), clock);
        counter.countAttempt("a");
        assertThat(counter.countAttempt("a")).isPresent();

        clock.advance(Duration.ofMinutes(10));

        assertThat(counter.countAttempt("a")).isEmpty();
    }

    @Test
    void countsKeysApart() {
        FixedWindowCounter<String> counter = new FixedWindowCounter<>(1, Duration.ofMinutes(10), clock);
        counter.countAttempt("a");

        assertThat(counter.countAttempt("a")).isPresent();
        assertThat(counter.countAttempt("b")).isEmpty();
    }

    @Test
    void dropsEndedWindowsOnceManyAreKept() {
        FixedWindowCounter<Integer> counter = new FixedWindowCounter<>(1, Duration.ofMinutes(1), clock);
        for (int key = 0; key < 10_000; key++) {
            counter.countAttempt(key);
        }
        assertThat(counter.size()).isEqualTo(10_000);

        clock.advance(Duration.ofMinutes(1));
        counter.countAttempt(-1);

        assertThat(counter.size()).isEqualTo(1);
    }
}
