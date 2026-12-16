package it.picus.geocoding.api;

import java.time.Instant;

/**
 * Outcome of a fallback geocoding. Coordinates are present only for {@link GeocodingStatus#FOUND}.
 *
 * @param confidence overall provider confidence (0..1); {@code confidenceStreetLevel}/{@code confidenceBuildingLevel} likewise
 * @param provinceVerified false when the provider returned no province information to validate against
 * @param fromCache true when served from the persistent cache (no provider call, no credit spent)
 */
public record GeocodingResult(
        GeocodingStatus status,
        Coordinates coordinates,
        GeocodeLevel level,
        Reliability reliability,
        Double confidence,
        Double confidenceStreetLevel,
        Double confidenceBuildingLevel,
        String resultType,
        String matchType,
        String formattedAddress,
        String provider,
        String attribution,
        Instant geocodedAt,
        boolean provinceVerified,
        boolean fromCache,
        String message) {

    public static final String PROVIDER = "GEOAPIFY";

    public boolean found() { return status == GeocodingStatus.FOUND && coordinates != null; }

    public static GeocodingResult failure(GeocodingStatus status, String message) {
        return new GeocodingResult(status, null, null, null, null, null, null, null, null, null, PROVIDER, null, null,
                false, false, message);
    }

    public GeocodingResult asCached() {
        return new GeocodingResult(status, coordinates, level, reliability, confidence, confidenceStreetLevel,
                confidenceBuildingLevel, resultType, matchType, formattedAddress, provider, attribution, geocodedAt,
                provinceVerified, true, message);
    }
}
