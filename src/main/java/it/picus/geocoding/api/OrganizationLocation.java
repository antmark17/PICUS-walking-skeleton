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
        Instant updatedAt) {

    public boolean hasPosition() { return coordinates != null; }
}
