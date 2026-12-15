package it.picus.geocoding.application;

import static it.picus.geocoding.GeoapifyJson.hit;
import static it.picus.geocoding.GeoapifyJson.response;
import static org.assertj.core.api.Assertions.assertThat;

import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

public class GeoapifyGeocodingFallbackTest {

    static class FakeTransport implements GeoapifyTransport {
        final List<Map<String, String>> calls = new ArrayList<>();
        Response next = new Response(200, response().add(hit()).build());
        Exception failure;
        @Override public Response search(Map<String, String> params) throws TransportTimeoutException, TransportIoException {
            calls.add(params);
            if (failure instanceof TransportTimeoutException t) throw t;
            if (failure instanceof TransportIoException i) throw i;
            return next;
        }
    }

    public static class MemoryCache implements GeocodeCache {
        final Map<String, GeocodingResult> data = new HashMap<>();
        final Map<String, Instant> expiry = new HashMap<>();
        @Override public Optional<GeocodingResult> find(String key, Instant now) {
            return expiry.containsKey(key) && expiry.get(key).isAfter(now) ? Optional.of(data.get(key)) : Optional.empty();
        }
        @Override public void store(String key, GeocodingResult r, Instant expiresAt) { data.put(key, r); expiry.put(key, expiresAt); }
    }

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-15T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return now; }
    }

    final FakeTransport transport = new FakeTransport();
    final MemoryCache cache = new MemoryCache();
    final MutableClock clock = new MutableClock();
    final GeocodingRequest req = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "12");

    GeoapifyGeocodingFallback service(String key, int budget) {
        return new GeoapifyGeocodingFallback(transport, cache, clock, true, key, budget, Duration.ofDays(365), Duration.ofDays(30),
                Duration.ofMinutes(15), Duration.ofMinutes(30));
    }

    @Test
    void withoutKeyNothingIsCalledAndSystemKeepsWorking() {
        var s = service("", 10);
        assertThat(s.isActive()).isFalse();
        GeocodingResult r = s.geocode(req);
        assertThat(r.status()).isEqualTo(GeocodingStatus.API_KEY_MISSING);
        assertThat(transport.calls).isEmpty();
        assertThat(cache.data).isEmpty();
        assertThat(service("   ", 10).isActive()).isFalse();
        assertThat(new GeoapifyGeocodingFallback(transport, cache, clock, false, "k", 10, Duration.ofDays(1), Duration.ofDays(1),
                Duration.ofMinutes(1), Duration.ofMinutes(1)).isActive()).isFalse();
    }

    @Test
    void sendsOnlyTheAddressFieldsAndNoKey() {
        service("k", 10).geocode(req);
        assertThat(transport.calls).hasSize(1);
        assertThat(transport.calls.get(0)).containsOnlyKeys("housenumber", "street", "city", "country", "filter", "lang", "limit", "format");
        assertThat(transport.calls.get(0)).containsEntry("street", "Via Toledo").containsEntry("city", "Napoli")
                .containsEntry("housenumber", "12").containsEntry("filter", "countrycode:it");
    }

    @Test
    void secondCallIsServedFromCacheWithoutProviderCall() {
        var s = service("k", 10);
        GeocodingResult first = s.geocode(req);
        GeocodingResult second = s.geocode(new GeocodingRequest("NAPOLI", "na", "Napoli", "via  TOLEDO", "12"));
        assertThat(first.fromCache()).isFalse();
        assertThat(second.fromCache()).isTrue();
        assertThat(second.coordinates()).isEqualTo(first.coordinates());
        assertThat(transport.calls).hasSize(1);
        assertThat(cache.expiry.values()).containsExactly(clock.now.plus(Duration.ofDays(365)));
    }

    @Test
    void cacheExpiresAndNegativeResultsAreCachedShorter() {
        transport.next = new GeoapifyTransport.Response(200, "{\"results\":[]}");
        var s = service("k", 10);
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.NOT_FOUND);
        assertThat(cache.expiry.values()).containsExactly(clock.now.plus(Duration.ofDays(30)));
        s.geocode(req);
        assertThat(transport.calls).hasSize(1);
        clock.now = clock.now.plus(Duration.ofDays(31));
        s.geocode(req);
        assertThat(transport.calls).hasSize(2);
    }

    @Test
    void transientFailuresAreNeverCached() {
        var s = service("k", 10);
        transport.failure = new GeoapifyTransport.TransportTimeoutException();
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.TIMEOUT);
        transport.failure = new GeoapifyTransport.TransportIoException();
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.UNAVAILABLE);
        transport.failure = null;
        transport.next = new GeoapifyTransport.Response(503, "");
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.UNAVAILABLE);
        transport.next = new GeoapifyTransport.Response(200, "garbage");
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.UNAVAILABLE);
        assertThat(cache.data).isEmpty();
    }

    @Test
    void quotaExhaustionSuspendsCallsThenRecovers() {
        var s = service("k", 10);
        transport.next = new GeoapifyTransport.Response(429, "");
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.QUOTA_EXHAUSTED);
        transport.next = new GeoapifyTransport.Response(200, response().add(hit()).build());
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.QUOTA_EXHAUSTED); // cooling down, no call
        assertThat(transport.calls).hasSize(1);
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(cache.data).hasSize(1);
    }

    @Test
    void rejectedKeyStopsFurtherCalls() {
        var s = service("bad", 10);
        transport.next = new GeoapifyTransport.Response(401, "");
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.API_KEY_REJECTED);
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.API_KEY_REJECTED);
        assertThat(transport.calls).hasSize(1);
        transport.next = new GeoapifyTransport.Response(403, "");
        clock.now = clock.now.plus(Duration.ofMinutes(31));
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.API_KEY_REJECTED);
        assertThat(transport.calls).hasSize(2);
    }

    @Test
    void dailyBudgetCapsProviderCalls() {
        var s = service("k", 2);
        for (int i = 1; i <= 4; i++) s.geocode(new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", String.valueOf(i)));
        assertThat(transport.calls).hasSize(2);
        assertThat(s.geocode(new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "50")).status())
                .isEqualTo(GeocodingStatus.QUOTA_EXHAUSTED);
        clock.now = clock.now.plus(Duration.ofDays(1));
        s.geocode(new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "99"));
        assertThat(transport.calls).hasSize(3);
    }

    @Test
    void invalidRequestsNeverReachTheProvider() {
        var s = service("k", 10);
        assertThat(s.geocode(null).status()).isEqualTo(GeocodingStatus.INVALID_REQUEST);
        assertThat(s.geocode(new GeocodingRequest("", "NA", "Napoli", "Via Toledo", "1")).status()).isEqualTo(GeocodingStatus.INVALID_REQUEST);
        assertThat(s.geocode(new GeocodingRequest("Napoli", "NA", "Napoli", " ", "1")).status()).isEqualTo(GeocodingStatus.INVALID_REQUEST);
        assertThat(transport.calls).isEmpty();
        transport.next = new GeoapifyTransport.Response(400, "bad");
        assertThat(s.geocode(req).status()).isEqualTo(GeocodingStatus.INVALID_REQUEST);
        assertThat(transport.calls).hasSize(1);
    }
}
