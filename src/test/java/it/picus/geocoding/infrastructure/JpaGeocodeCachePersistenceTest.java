package it.picus.geocoding.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.api.Reliability;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

/** @DataJpaTest runs on an isolated in-memory H2: the operational database is never touched. */
@DataJpaTest
@Import(JpaGeocodeCache.class)
class JpaGeocodeCachePersistenceTest {
    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    @Autowired JpaGeocodeCache cache;
    @Autowired TestEntityManager em;

    private GeocodingResult found(double lat) {
        return new GeocodingResult(GeocodingStatus.FOUND, new Coordinates(lat, 14.2497), GeocodeLevel.BUILDING, Reliability.HIGH,
                0.98, 0.99, 0.97, "building", "full_match", "Via Toledo 12, Napoli", "GEOAPIFY",
                "© OpenStreetMap contributors; Powered by Geoapify", NOW, true, false, "ok");
    }

    @Test
    void roundTripKeepsSourcePrecisionReliabilityAndDate() {
        cache.store("IT|NAPOLI|NA|VIA TOLEDO|12", found(40.8481), NOW.plusSeconds(3600));
        em.flush();
        em.clear();
        GeocodingResult r = cache.find("IT|NAPOLI|NA|VIA TOLEDO|12", NOW).orElseThrow();
        assertThat(r.fromCache()).isTrue();
        assertThat(r.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(r.coordinates()).isEqualTo(new Coordinates(40.8481, 14.2497));
        assertThat(r.level()).isEqualTo(GeocodeLevel.BUILDING);
        assertThat(r.reliability()).isEqualTo(Reliability.HIGH);
        assertThat(r.confidence()).isEqualTo(0.98);
        assertThat(r.confidenceBuildingLevel()).isEqualTo(0.97);
        assertThat(r.provider()).isEqualTo("GEOAPIFY");
        assertThat(r.geocodedAt()).isEqualTo(NOW);
        assertThat(r.attribution()).contains("OpenStreetMap");
        assertThat(r.provinceVerified()).isTrue();
    }

    @Test
    void expiredEntriesAreIgnoredAndRefreshDoesNotDuplicate() {
        cache.store("k", found(40.1), NOW.minusSeconds(1));
        em.flush(); em.clear();
        assertThat(cache.find("k", NOW)).isEmpty();
        cache.store("k", found(40.2), NOW.plusSeconds(60));
        em.flush(); em.clear();
        assertThat(cache.find("k", NOW).orElseThrow().coordinates().latitude()).isEqualTo(40.2);
        assertThat(em.getEntityManager().createQuery("select count(e) from GeocodeCacheEntity e", Long.class).getSingleResult()).isEqualTo(1L);
    }

    @Test
    void negativeOutcomesAreStoredWithoutCoordinates() {
        GeocodingResult nf = GeocodingResult.failure(GeocodingStatus.NOT_FOUND, "Nessun risultato");
        cache.store("n", new GeocodingResult(nf.status(), null, null, null, null, null, null, null, null, null, nf.provider(),
                null, NOW, false, false, nf.message()), NOW.plusSeconds(60));
        em.flush(); em.clear();
        GeocodingResult r = cache.find("n", NOW).orElseThrow();
        assertThat(r.status()).isEqualTo(GeocodingStatus.NOT_FOUND);
        assertThat(r.coordinates()).isNull();
    }
}
