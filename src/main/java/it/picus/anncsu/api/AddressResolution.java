package it.picus.anncsu.api;

import java.util.List;

/**
 * Result of resolving an {@link AddressQuery}. Coordinates are present only when the address was identified
 * unambiguously AND ANNCSU holds reliable coordinates for it; they are never estimated.
 *
 * @param fallbackSuggested true when a fallback geocoder (Geoapify, V36.5.1) may be asked for coordinates
 * @param alternativeAccesses other ANNCSU accesses merged under the same civic number
 */
public record AddressResolution(
        ResolutionStatus status,
        MunicipalityRef municipality,
        StreetRef street,
        CivicRef civic,
        GeoPoint point,
        MatchQuality streetMatch,
        boolean fallbackSuggested,
        int alternativeAccesses,
        List<MunicipalityRef> municipalityCandidates,
        List<StreetRef> streetCandidates,
        List<CivicRef> civicCandidates,
        String message) {

    public boolean hasCoordinates() { return point != null; }
}
