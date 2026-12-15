package it.picus.anncsu.api;

import java.util.List;

/**
 * Read-only port over the local ANNCSU archive, reusable by every registry (OPT, operators, organizations).
 * The three search methods are the backend contract of the future frontend autocomplete; {@link #resolve} is
 * the contract of the future save-time geocoding (with a Geoapify fallback when
 * {@link AddressResolution#fallbackSuggested()} is set).
 */
public interface AddressLookup {
    ArchiveInfo archiveInfo();

    /** Municipalities whose name matches {@code text} (exact first, then prefix/word match). */
    List<MunicipalityRef> searchMunicipalities(String text, int limit);

    /** Streets of one municipality matching {@code text}, best match first. */
    List<StreetRef> searchStreets(String municipalityIstat, String text, int limit);

    /** Civic numbers of one street whose label starts with {@code text} (empty text lists all), in numeric order. */
    List<CivicRef> searchCivics(String municipalityIstat, long streetId, String text, int limit);

    AddressResolution resolve(AddressQuery query);

    /**
     * Street-level resolution (the civic of the query is ignored): when the street is identified uniquely and enough of its
     * civics are geolocated, returns {@link ResolutionStatus#RESOLVED_STREET_LEVEL} with a representative, approximate point.
     */
    AddressResolution resolveStreet(AddressQuery query);
}
