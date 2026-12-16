package it.picus.geocoding.application;

import it.picus.geocoding.api.GeocodingResult;
import java.time.Instant;
import java.util.Optional;

/** Persistent cache of geocoding outcomes, keyed by normalised address. */
public interface GeocodeCache {
    /** @return a non-expired entry, if any */
    Optional<GeocodingResult> find(String key, Instant now);

    /** Inserts or refreshes the entry; never throws on a concurrent duplicate. */
    void store(String key, GeocodingResult result, Instant expiresAt);
}
