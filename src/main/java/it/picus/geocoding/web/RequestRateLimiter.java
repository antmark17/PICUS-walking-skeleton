package it.picus.geocoding.web;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Sliding-window limiter per key (the authenticated user), in memory. */
final class RequestRateLimiter {
    private final int max;
    private final long windowMillis;
    private final Clock clock;
    private final Map<String, Deque<Long>> hits = new HashMap<>();

    RequestRateLimiter(int max, long windowMillis, Clock clock) {
        this.max = max;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    synchronized boolean tryAcquire(String key) {
        long now = clock.millis();
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!q.isEmpty() && now - q.peekFirst() >= windowMillis) q.pollFirst();
        if (q.size() >= max) return false;
        q.addLast(now);
        if (hits.size() > 1000) hits.values().removeIf(d -> d.isEmpty() || now - d.peekLast() >= windowMillis);
        return true;
    }
}
