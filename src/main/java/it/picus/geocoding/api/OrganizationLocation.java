package it.picus.geocoding.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Server-side verified position of an organisation's registered address. {@code fingerprint} binds it to the exact
 * city + address text it was computed for: when the text changes the record is stale and is never reused.
 */
public record OrganizationLocation(
        UUID organizationId,
        String fingerprint,
        LocationStatus status,
        LocationSource source,
        Coordinates coordinates,
        GeocodeLevel level,
        Reliability reliability,
        boolean exact,
        Double confidence,
        String provinceCode,
        String anncsuStatus,
        Instant geocodedAt,
        Instant updatedAt,
        /** Machine-readable cause when there is no position, e.g. {@code ANNCSU:STREET_NOT_FOUND|GEOAPIFY:LOW_CONFIDENCE|detail}. */
        String reason) {

    /** Marker stored in {@code anncsuStatus} when the provider could not answer (no key, quota, timeout): retry later. */
    public static final String RETRY_PREFIX = "RETRY_";

    public boolean needsRetry() { return anncsuStatus != null && anncsuStatus.startsWith(RETRY_PREFIX); }

    public boolean hasPosition() { return coordinates != null; }
}
