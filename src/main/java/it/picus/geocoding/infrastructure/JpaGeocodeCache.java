package it.picus.geocoding.infrastructure;

import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.application.GeocodeCache;
import java.time.Instant;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaGeocodeCache implements GeocodeCache {

    /** Bump when the evaluation rules change in a way that can turn a past negative into a positive. */
    static final int ALGORITHM_VERSION = 2;

    private final SpringDataGeocodeCacheRepository repository;

    public JpaGeocodeCache(SpringDataGeocodeCacheRepository repository) { this.repository = repository; }

    @Override
    @Transactional(readOnly = true)
    public Optional<GeocodingResult> find(String key, Instant now) {
        return repository.findByCacheKey(key).filter(e -> e.expiresAt.isAfter(now))
                // positive answers stay valid forever; "no result" answers made by an older algorithm are asked again
                .filter(e -> GeocodingStatus.FOUND.name().equals(e.status) || (e.algoVersion != null && e.algoVersion >= ALGORITHM_VERSION))
                .map(JpaGeocodeCache::toResult);
    }

    @Override
    @Transactional
    public void store(String key, GeocodingResult r, Instant expiresAt) {
        try {
            GeocodeCacheEntity e = repository.findByCacheKey(key).orElseGet(GeocodeCacheEntity::new);
            e.cacheKey = key;
            e.status = r.status().name();
            e.latitude = r.coordinates() == null ? null : r.coordinates().latitude();
            e.longitude = r.coordinates() == null ? null : r.coordinates().longitude();
            e.level = r.level() == null ? null : r.level().name();
            e.reliability = r.reliability() == null ? null : r.reliability().name();
            e.confidence = r.confidence();
            e.confidenceStreet = r.confidenceStreetLevel();
            e.confidenceBuilding = r.confidenceBuildingLevel();
            e.resultType = cut(r.resultType(), 40);
            e.matchType = cut(r.matchType(), 40);
            e.formatted = cut(r.formattedAddress(), 600);
            e.provider = r.provider();
            e.attribution = cut(r.attribution(), 600);
            e.provinceVerified = r.provinceVerified();
            e.message = cut(r.message(), 300);
            e.geocodedAt = r.geocodedAt() != null ? r.geocodedAt() : Instant.now(); // negative answers have no position date
            e.expiresAt = expiresAt;
            e.algoVersion = ALGORITHM_VERSION;
            repository.saveAndFlush(e);
        } catch (DataIntegrityViolationException concurrentInsert) {
            // another request cached the same address first: nothing to do
        }
    }

    private static GeocodingResult toResult(GeocodeCacheEntity e) {
        return new GeocodingResult(GeocodingStatus.valueOf(e.status),
                e.latitude == null ? null : new Coordinates(e.latitude, e.longitude),
                e.level == null ? null : GeocodeLevel.valueOf(e.level),
                e.reliability == null ? null : Reliability.valueOf(e.reliability),
                e.confidence, e.confidenceStreet, e.confidenceBuilding, e.resultType, e.matchType, e.formatted,
                e.provider, e.attribution, e.geocodedAt, e.provinceVerified, true, e.message);
    }

    private static String cut(String s, int max) { return s == null || s.length() <= max ? s : s.substring(0, max); }
}
