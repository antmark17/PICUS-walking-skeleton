package it.picus.geocoding.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RequestRateLimiterTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final Clock clock = new Clock() {
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return Instant.ofEpochMilli(now.get()); }
    };

    @Test
    void blocksAfterTheLimitPerUserAndRecoversWhenTheWindowSlides() {
        RequestRateLimiter limiter = new RequestRateLimiter(2, 60_000, clock);
        assertThat(limiter.tryAcquire("banco")).isTrue();
        assertThat(limiter.tryAcquire("banco")).isTrue();
        assertThat(limiter.tryAcquire("banco")).isFalse();
        assertThat(limiter.tryAcquire("altro")).isTrue();      // independent per user
        now.addAndGet(60_001);
        assertThat(limiter.tryAcquire("banco")).isTrue();
    }
}
