package com.orelse.evmobility.security.ratelimit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory fixed-window counters. Per application instance: with several instances behind a load
 * balancer each instance counts separately (documented limitation; a shared store can replace this class).
 * Keys never contain secrets: only client IPs, normalized emails or user IDs.
 */
@Component
public class RateLimiter {

    private record Window(long startMs, long lengthMs, int count) {}

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Counts one event. Returns 0 if allowed, otherwise the seconds until the window resets. */
    public long hit(String key, int limit, long windowSeconds) {
        long now = clock.millis();
        long length = windowSeconds * 1000L;
        Window w = windows.compute(key, (k, old) -> old == null || now - old.startMs() >= old.lengthMs()
                ? new Window(now, length, 1)
                : new Window(old.startMs(), old.lengthMs(), old.count() + 1));
        return w.count() <= limit ? 0 : retryAfter(w, now);
    }

    /** Returns the seconds until the key is usable again if it is already over the limit; 0 otherwise. Does not count. */
    public long blockedFor(String key, int limit) {
        long now = clock.millis();
        Window w = windows.get(key);
        if (w == null || now - w.startMs() >= w.lengthMs() || w.count() < limit) {
            return 0;
        }
        return retryAfter(w, now);
    }

    public void reset(String key) {
        windows.remove(key);
    }

    private static long retryAfter(Window w, long now) {
        return Math.max(1, (w.startMs() + w.lengthMs() - now + 999) / 1000);
    }

    /** Clears every counter. Used by tests; harmless in production (only relaxes limits momentarily). */
    public void evictAllForTests() {
        windows.clear();
    }

    @Scheduled(fixedDelay = 300_000)
    public void evictExpired() {
        long now = clock.millis();
        windows.entrySet().removeIf(e -> now - e.getValue().startMs() >= e.getValue().lengthMs());
    }
}
