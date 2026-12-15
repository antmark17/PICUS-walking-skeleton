package it.picus.geocoding.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.application.GeoapifyGeocodingFallback;
import it.picus.geocoding.application.GeoapifyGeocodingFallbackTest.MemoryCache;
import org.junit.jupiter.api.Test;

/**
 * OPTIONAL live check against the real Geoapify API: at most 2 requests (2 credits).
 * Skipped unless BOTH the environment variable PICUS_GEOAPIFY_API_KEY is set and {@code -Dpicus.geocoding.live=true}.
 * Run: {@code PICUS_GEOAPIFY_API_KEY=... ./mvnw test -Dtest=GeoapifyLiveSmokeTest -Dpicus.geocoding.live=true}
 */
class GeoapifyLiveSmokeTest {

    @Test
    void realProviderAnswersForAWellKnownNeapolitanAddressAndSecondCallIsCached() {
        String key = System.getenv("PICUS_GEOAPIFY_API_KEY");
        assumeTrue(key != null && !key.isBlank() && Boolean.getBoolean("picus.geocoding.live"), "live test disabled");
        var transport = new JdkGeoapifyTransport("https://api.geoapify.com", key, 3000, 5000);
        var service = new GeoapifyGeocodingFallback(transport, new MemoryCache(), true, key, 5, 365, 30);
        var req = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "1");
        GeocodingResult first = service.geocode(req);
        System.out.println("[GEOAPIFY-LIVE] status=" + first.status() + " level=" + first.level() + " reliability=" + first.reliability()
                + " confidence=" + first.confidence() + " type=" + first.resultType());
        GeocodingResult second = service.geocode(req);
        assertThat(second.fromCache()).isTrue();
    }
}
