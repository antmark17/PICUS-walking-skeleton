package it.picus.geocoding.api;

public enum GeocodingStatus {
    /** A validated position was found (see {@link GeocodeLevel} for what it designates). */
    FOUND,
    /** The provider answered but confidence is too low to use any candidate. */
    LOW_CONFIDENCE,
    /** Several distant candidates of equal standing: the user must disambiguate. */
    AMBIGUOUS,
    NOT_FOUND,
    /** Candidates exist but none matches the requested municipality/province/street. */
    REJECTED,
    INVALID_REQUEST,
    /** No API key configured: the fallback is inactive (the system keeps working on ANNCSU alone). */
    API_KEY_MISSING,
    API_KEY_REJECTED,
    QUOTA_EXHAUSTED,
    TIMEOUT,
    UNAVAILABLE
}
