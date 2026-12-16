package it.picus.anncsu.api;

public enum ResolutionStatus {
    /** Municipality, street and civic identified, coordinates available. */
    RESOLVED,
    /** Address identified in ANNCSU but without reliable coordinates: a fallback geocoder is needed. */
    RESOLVED_NO_COORDINATES,
    /** Street identified uniquely; the point is a representative position computed from its geolocated civics (approximate). */
    RESOLVED_STREET_LEVEL,
    AMBIGUOUS_MUNICIPALITY,
    AMBIGUOUS_STREET,
    AMBIGUOUS_CIVIC,
    MUNICIPALITY_NOT_FOUND,
    STREET_NOT_FOUND,
    CIVIC_NOT_FOUND,
    INVALID_INPUT,
    /** The local ANNCSU archive has not been imported (or cannot be opened). */
    ARCHIVE_UNAVAILABLE
}
