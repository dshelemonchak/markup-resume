package io.github.dshelemonchak.markupresume.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class FixedWindowCounter<K> {

    private static final int SWEEP_AT = 10_000;

    private final int limit;
    private final long windowMillis;
    private final Clock clock;
    private final ConcurrentHashMap<K, Window> windows = new ConcurrentHashMap<>();

    private record Window(int count, long endsAt) {}

    public FixedWindowCounter(int limit, Duration window, Clock clock) {
        this.limit = limit;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    public Optional<Duration> countAttempt(K key) {
        long now = clock.millis();
        if (windows.size() >= SWEEP_AT) {
            windows.values().removeIf(window -> window.endsAt() <= now);
        }
        Window window = windows.compute(
                key,
                (ignored, counted) -> counted == null || counted.endsAt() <= now
                        ? new Window(1, now + windowMillis)
                        : new Window(counted.count() + 1, counted.endsAt()));
        if (window.count() <= limit) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofSeconds((window.endsAt() - now + 999) / 1000));
    }

    int size() {
        return windows.size();
    }
}
